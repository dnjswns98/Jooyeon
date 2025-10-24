package com.ordermatcher.redis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordermatcher.model.Order;
import io.lettuce.core.Range;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public class RedisOrderReader {
    private static final Logger LOG = LoggerFactory.getLogger(RedisOrderReader.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    
    private final RedisCommands<String, String> redisCommands;
    
    public RedisOrderReader(RedisCommands<String, String> redisCommands) {
        this.redisCommands = redisCommands;
    }
    
    /**
     * 특정 종목의 매수/매도 주문들을 가격순으로 조회
     * @param stockCode 종목코드
     * @param orderType "buy" or "sell"
     * @return 가격순으로 정렬된 주문 리스트
     */
    public List<Order> getOrdersByPrice(String stockCode, String orderType) {
        String orderbookKey = String.format("orderbook:%s:%s", stockCode, orderType.toLowerCase());
        List<Order> orders = new ArrayList<>();
        
        try {
            // 매수: 높은 가격순 (ZREVRANGE), 매도: 낮은 가격순 (ZRANGE)
            List<String> orderIds; // Set에서 List로 변경
            if ("buy".equalsIgnoreCase(orderType)) {
                orderIds = redisCommands.zrevrange(orderbookKey, 0, -1); // 높은 가격순
            } else {
                orderIds = redisCommands.zrange(orderbookKey, 0, -1); // 낮은 가격순
            }
            
            for (String orderId : orderIds) {
                String orderKey = String.format("order:%s", orderId);
                String orderJson = redisCommands.get(orderKey);
                
                if (orderJson != null) {
                    try {
                        Order order = OBJECT_MAPPER.readValue(orderJson, Order.class);
                        orders.add(order);
                    } catch (Exception e) {
                        LOG.warn("Failed to parse order JSON: {}", orderId, e);
                    }
                }
            }
            
            LOG.debug("Retrieved {} {} orders for stock: {}", orders.size(), orderType, stockCode);
            
        } catch (Exception e) {
            LOG.error("Failed to get orders for stock: {} type: {}", stockCode, orderType, e);
        }
        
        return orders;
    }
    
    /**
     * 특정 가격 이상/이하의 주문들만 조회
     */
    public List<Order> getOrdersByPriceRange(String stockCode, String orderType, Long targetPrice) {
        String orderbookKey = String.format("orderbook:%s:%s", stockCode, orderType.toLowerCase());
        List<Order> orders = new ArrayList<>();
        
        try {
            List<String> orderIds;
            if ("buy".equalsIgnoreCase(orderType)) {
                // 매수: targetPrice 이상의 주문들
                Range<Double> range = Range.create(targetPrice.doubleValue(), Double.POSITIVE_INFINITY);
                orderIds = redisCommands.zrangebyscore(orderbookKey, range);
            } else {
                // 매도: targetPrice 이하의 주문들  
                Range<Double> range = Range.create(Double.NEGATIVE_INFINITY, targetPrice.doubleValue());
                orderIds = redisCommands.zrangebyscore(orderbookKey, range);
            }
            
            for (String orderId : orderIds) {
                String orderKey = String.format("order:%s", orderId);
                String orderJson = redisCommands.get(orderKey);
                
                if (orderJson != null) {
                    try {
                        Order order = OBJECT_MAPPER.readValue(orderJson, Order.class);
                        orders.add(order);
                    } catch (Exception e) {
                        LOG.warn("Failed to parse order JSON: {}", orderId, e);
                    }
                }
            }
            
        } catch (Exception e) {
            LOG.error("Failed to get orders by price range", e);
        }
        
        return orders;
    }
}