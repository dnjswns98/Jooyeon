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

/**
 * Redis Sink for Order Book System
 * 
 * CDC 데이터를 받아서 Redis 호가북을 실시간으로 업데이트하는 Flink Sink
 * 
 * 처리 로직:
 * - OPEN 상태: 새 주문을 Redis에 저장 (개별 주문, 사용자 주문 목록, 호가북에 추가)
 * - DELETED 상태: 기존 주문을 Redis에서 제거 (개별 삭제 처리)
 */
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
    /**
     * CDC에서 전달받은 Order를 Redis에 처리
     */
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
    /**
     * 새 주문을 Redis에 저장
     * 
     * Redis 저장 구조:
     * 1. order:{offerId} - 개별 주문 상세 정보 (JSON)
     * 2. user:{userId}:active_orders - 사용자별 활성 주문 ID 목록 (Set)
     * 3. orderbook:{stockCode}:{type} - 종목별 호가북 (Sorted Set, price가 score)
     */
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
    /**
     * 삭제된 주문을 Redis에서 제거
     * 
     * CDC DELETE 연산에 의해 호출됨 (주문 취소, 계정 초기화 등)
     * 개별 주문 단위로 삭제 처리
     * 
     * 삭제 대상:
     * 1. order:{offerId} - 개별 주문 데이터
     * 2. user:{userId}:active_orders에서 해당 주문 ID 제거
     * 3. orderbook:{stockCode}:{type}에서 해당 주문 제거
     */
    private void handleCancelledOrder(Order order) throws Exception {
        String orderKey = String.format("order:%s", order.offerId);
        String userActiveOrdersKey = String.format("user:%s:active_orders", order.userId);
        String orderbookKey = String.format("orderbook:%s:%s", order.stockCode, order.type.toLowerCase());
        
        // 1. 개별 주문 삭제
        Long deletedCount = redisCommands.del(orderKey);
        
        // 2. 사용자 활성 주문 목록에서 제거
        redisCommands.srem(userActiveOrdersKey, order.offerId);
        
        // 3. 호가북에서 제거
        redisCommands.zrem(orderbookKey, order.offerId);
        
        if (deletedCount > 0) {
            LOG.info("Deleted order - User: {}, Stock: {}, Type: {}, OfferID: {}", 
                order.userId, order.stockCode, order.type, order.offerId);
        } else {
            LOG.warn("Order not found for deletion - OfferID: {}", order.offerId);
        }
    }
}