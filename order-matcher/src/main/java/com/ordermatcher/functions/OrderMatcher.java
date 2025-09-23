package com.ordermatcher.functions;

import com.ordermatcher.model.ExecutedOrder;
import com.ordermatcher.model.Order;
import com.ordermatcher.model.Trade;
import com.ordermatcher.redis.RedisOrderReader;
import com.ordermatcher.redis.RedisManager;
import io.lettuce.core.api.sync.RedisCommands;

import org.apache.flink.api.common.functions.OpenContext;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.ProcessFunction;
import org.apache.flink.util.Collector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public class OrderMatcher extends ProcessFunction<Trade, ExecutedOrder> {
    private static final Logger LOG = LoggerFactory.getLogger(OrderMatcher.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    
    private final String redisHost;
    private final int redisPort;
    private final String redisPassword;
    
    private transient RedisManager redisManager;
    private transient RedisCommands<String, String> redisCommands;
    private transient RedisOrderReader orderReader;
    
    public OrderMatcher(String redisHost, int redisPort, String redisPassword) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.redisPassword = redisPassword;
    }
    
    @Override
    public void open(OpenContext openContext) throws Exception {
        super.open(openContext);
        redisManager = new RedisManager(redisHost, redisPort, redisPassword);
        redisCommands = redisManager.getCommands();
        orderReader = new RedisOrderReader(redisCommands);
        LOG.info("OrderMatcher opened successfully with Redis connection");
    }
    
    @Override
    public void close() throws Exception {
        if (redisManager != null) {
            redisManager.close();
        }
        super.close();
    }
    
    @Override
    public void processElement(Trade trade, ProcessFunction<Trade, ExecutedOrder>.Context context, 
                              Collector<ExecutedOrder> collector) throws Exception {
        try {
            LOG.info("Processing trade: {} {} {} @ {}", 
                    trade.symbol, trade.side, trade.volume, trade.price);
            LOG.info("==========================");
            
            // Trade의 side에 따라 반대편 주문 조회
            String targetOrderType;
            if (trade.isBuyTrade()) {
                // 매수 체결 -> 매도 주문과 매칭
                targetOrderType = "sell";
            } else if (trade.isSellTrade()) {
                // 매도 체결 -> 매수 주문과 매칭
                targetOrderType = "buy";
            } else {
                LOG.debug("Unknown trade side, skipping: {}", trade.side);
                return;
            }
            
            // Redis에서 해당 종목의 주문 조회
            List<Order> matchingOrders = orderReader.getOrdersByPriceRange(
                    trade.symbol, targetOrderType, trade.price);
            
            if (matchingOrders.isEmpty()) {
                LOG.debug("No matching {} orders found for trade: {}", targetOrderType, trade);
                return;
            }
            
            LOG.info("Found {} matching {} orders for trade", matchingOrders.size(), targetOrderType);
            
            // 매칭 로직 실행
            long remainingVolume = trade.volume;
            
            for (Order order : matchingOrders) {
                if (remainingVolume <= 0) {
                    break;
                }
                
                // 가격 매칭 확인
                if (!isPriceMatching(trade, order)) {
                    continue;
                }
                
                // 체결 수량 계산
                long executedQuantity = Math.min(remainingVolume, order.quantity);
                
                try {
                    // Redis 업데이트 (트랜잭션 적용)
                    updateOrderInRedis(order, executedQuantity);
                    
                    // 성공한 경우에만 ExecutedOrder 생성
                    ExecutedOrder executedOrder = new ExecutedOrder(
                            UUID.randomUUID(), // tradeId (비멱등)
                            convertBase64ToUUID(order.offerId), // Base64 → UUID 변환
                            (int) executedQuantity,
                            trade.price
                    );
                    
                    collector.collect(executedOrder);
                    remainingVolume -= executedQuantity;
                    
                    LOG.info("Order matched: OfferId={}, ExecutedQty={}, Price={}, RemainingVolume={}", 
                            order.offerId, executedQuantity, trade.price, remainingVolume);
                            
                } catch (Exception redisEx) {
                    LOG.error("Failed to update Redis for order {}, skipping to next order", order.offerId, redisEx);
                    // 이 주문은 건너뛰고 다음 주문으로 계속
                    continue;
                }
            }
            
        } catch (Exception e) {
            LOG.error("Failed to process trade: {}", trade, e);
            // 에러가 발생해도 전체 스트림을 중단하지 않음
        }
    }
    
    /**
     * Redis에서 주문 수량 업데이트 (부분체결 처리) - 트랜잭션 적용
     */
    private void updateOrderInRedis(Order order, long executedQuantity) {
        try {
            redisCommands.multi(); // 트랜잭션 시작
            
            String orderKey = String.format("order:%s", order.offerId);
            long remainingQuantity = order.quantity - executedQuantity;
            
            if (remainingQuantity <= 0) {
                // 완전 체결: Redis에서 주문 삭제 (트랜잭션 내에서)
                deleteOrderFromRedisInTransaction(order);
                LOG.info("Order fully executed and will be removed: {}", order.offerId);
            } else {
                // 부분 체결: 수량 업데이트
                order.quantity = remainingQuantity;
                String updatedOrderJson = OBJECT_MAPPER.writeValueAsString(order);
                redisCommands.set(orderKey, updatedOrderJson);
                LOG.info("Order partially executed, remaining quantity: {}", remainingQuantity);
            }
            
            redisCommands.exec(); // 트랜잭션 커밋
            LOG.debug("Redis transaction committed for order: {}", order.offerId);
            
        } catch (Exception e) {
            try {
                redisCommands.discard(); // 트랜잭션 롤백
                LOG.error("Redis transaction rolled back for order: {}", order.offerId);
            } catch (Exception rollbackEx) {
                LOG.error("Failed to rollback Redis transaction", rollbackEx);
            }
            LOG.error("Failed to update order in Redis: {}", order.offerId, e);
            throw new RuntimeException("Redis update failed for order: " + order.offerId, e);
        }
    }
    
    /**
     * 트랜잭션 내에서 Redis 주문 완전 삭제
     * 주의: 이 메서드는 이미 MULTI가 호출된 상태에서 실행되어야 함
     */
    private void deleteOrderFromRedisInTransaction(Order order) {
        try {
            String orderKey = String.format("order:%s", order.offerId);
            String userActiveOrdersKey = String.format("user:%s:active_orders", order.userId);
            String orderbookKey = String.format("orderbook:%s:%s", 
                    order.stockCode, order.type.toLowerCase());
            
            // 트랜잭션 내에서 실행되므로 multi/exec 호출하지 않음
            // 1. 개별 주문 삭제
            redisCommands.del(orderKey);
            
            // 2. 사용자 활성 주문 목록에서 제거
            redisCommands.srem(userActiveOrdersKey, order.offerId);
            
            // 3. 호가북에서 제거
            redisCommands.zrem(orderbookKey, order.offerId);
            
            LOG.info("Order deletion commands queued in transaction: {}", order.offerId);
            
        } catch (Exception e) {
            LOG.error("Failed to queue delete commands for order: {}", order.offerId, e);
            throw e; // 상위에서 트랜잭션 롤백 처리
        }
    }
    
    /**
     * 독립적인 트랜잭션으로 주문 삭제 (취소 시 사용)
     */
    private void deleteOrderFromRedis(Order order) {
        try {
            redisCommands.multi();
            deleteOrderFromRedisInTransaction(order);
            redisCommands.exec();
            LOG.info("Order completely removed from Redis: {}", order.offerId);
        } catch (Exception e) {
            try {
                redisCommands.discard();
            } catch (Exception rollbackEx) {
                LOG.error("Failed to rollback transaction", rollbackEx);
            }
            LOG.error("Failed to delete order from Redis: {}", order.offerId, e);
            throw new RuntimeException("Redis delete failed for order: " + order.offerId, e);
        }
    }
    
    /**
     * Base64로 인코딩된 offer ID를 UUID 문자열로 변환
     */
    private String convertBase64ToUUID(String base64OfferId) {
        try {
            // Base64 디코딩
            byte[] bytes = Base64.getDecoder().decode(base64OfferId);
            
            if (bytes.length != 16) {
                LOG.warn("Invalid Base64 UUID length: {} bytes, expected 16", bytes.length);
                return base64OfferId; // 변환 실패시 원본 반환
            }
            
            ByteBuffer bb = ByteBuffer.wrap(bytes);
            
            // UUID 생성
            long high = bb.getLong();
            long low = bb.getLong();
            UUID uuid = new UUID(high, low);
            
            return uuid.toString();
        } catch (Exception e) {
            LOG.error("Failed to convert Base64 to UUID: {}", base64OfferId, e);
            return base64OfferId; // 변환 실패시 원본 반환
        }
    }
    
    /**
     * 가격 매칭 여부 확인
     */
    private boolean isPriceMatching(Trade trade, Order order) {
        if (trade.isBuyTrade()) {
            // 매수 체결 -> 매도 주문가격이 체결가격 이하여야 함
            return order.price <= trade.price;
        } else {
            // 매도 체결 -> 매수 주문가격이 체결가격 이상이어야 함
            return order.price >= trade.price;
        }
    }
}