package com.orderbook.sink;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderbook.Order;
import com.orderbook.redis.RedisManager;
import io.lettuce.core.api.sync.RedisCommands;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.sink.RichSinkFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

public class RedisSink extends RichSinkFunction<Order> {
    private static final Logger LOG = LoggerFactory.getLogger(RedisSink.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    
    private transient RedisManager redisManager;
    private transient RedisCommands<String, String> redisCommands;
    
    private final String redisHost;
    private final int redisPort;
    private final String redisPassword;
    
    public RedisSink(String redisHost, int redisPort, String redisPassword) {
        this.redisHost = redisHost;
        this.redisPort = redisPort;
        this.redisPassword = redisPassword;
    }
    
    @Override
    public void open(Configuration parameters) throws Exception {
        super.open(parameters);
        redisManager = new RedisManager(redisHost, redisPort, redisPassword);
        redisCommands = redisManager.getCommands();
        LOG.info("RedisSink opened successfully");
    }
    
    @Override
    public void close() throws Exception {
        if (redisManager != null) {
            redisManager.close();
        }
        super.close();
    }
    
    @Override
    public void invoke(Order order, Context context) throws Exception {
        try {
            if ("OPEN".equals(order.status)) {
                handleNewOrder(order);
            } else if ("CANCELLED".equals(order.status)) {
                handleCancelledOrder(order);
            } else {
                LOG.warn("RedisSink - Unknown status : {}", order.status);
            }
        } catch (Exception e) {
            LOG.error("Failed to process order: {}", order, e);
            throw e;
        }
    }
    
    private void handleNewOrder(Order order) throws Exception {
        String orderJson = OBJECT_MAPPER.writeValueAsString(order);
        String orderKey = String.format("order:%s", order.offerId);
        String userActiveOrdersKey = String.format("user:%s:active_orders", order.userId);
        String orderbookKey = String.format("orderbook:%s:%s", order.stockCode, order.type.toLowerCase());
        
        // 1. 개별 주문 저장
        redisCommands.set(orderKey, orderJson);
        
        // 2. 사용자 활성 주문 목록에 추가
        redisCommands.sadd(userActiveOrdersKey, order.offerId);
        
        // 3. 종목별 호가북에 추가 (가격을 score로 사용)
        redisCommands.zadd(orderbookKey, order.price, order.offerId);
        
        LOG.info("New order saved - User: {}, Stock: {}, Price: {}, Quantity: {}", 
            order.userId, order.stockCode, order.price, order.quantity);
    }
    
    private void handleCancelledOrder(Order order) throws Exception {
        String userActiveOrdersKey = String.format("user:%s:active_orders", order.userId);
        
        // 1. 사용자의 모든 활성 주문 ID 조회
        Set<String> activeOrderIds = redisCommands.smembers(userActiveOrdersKey);
        
        if (activeOrderIds.isEmpty()) {
            LOG.info("No active orders found for user: {}", order.userId);
            return;
        }
        
        int deletedCount = 0;
        
        // 2. 각 주문에 대해 삭제 처리
        for (String orderId : activeOrderIds) {
            String orderKey = String.format("order:%s", orderId);
            String orderJson = redisCommands.get(orderKey);
            
            if (orderJson != null) {
                try {
                    Order existingOrder = OBJECT_MAPPER.readValue(orderJson, Order.class);
                    
                    // 개별 주문 삭제
                    redisCommands.del(orderKey);
                    
                    // 호가북에서 제거
                    String orderbookKey = String.format("orderbook:%s:%s", 
                        existingOrder.stockCode, existingOrder.type.toLowerCase());
                    redisCommands.zrem(orderbookKey, orderId);
                    
                    deletedCount++;
                    LOG.info("Deleted order: {} for user: {}", orderId, order.userId);
                    
                } catch (Exception e) {
                    LOG.warn("Failed to parse order JSON for deletion: {}", orderId, e);
                }
            }
        }
        
        // 3. 사용자 활성 주문 목록 전체 삭제
        redisCommands.del(userActiveOrdersKey);
        
        LOG.info("Cancelled all orders for user: {} - Total deleted: {}", order.userId, deletedCount);
    }
}