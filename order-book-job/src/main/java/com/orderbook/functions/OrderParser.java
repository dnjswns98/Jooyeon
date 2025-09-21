package com.orderbook.functions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderbook.Order;
import org.apache.flink.api.common.functions.MapFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CDC JSON 메시지를 Order POJO로 변환하는 파서
 *
 * 처리 규칙:
 * - INSERT (op="c") → after 데이터에서 Order 생성
 * - UPDATE (op="u") → after 데이터에서 Order 생성 (이후 데이터만)
 * - DELETE (op="d") → 필터링 (null 반환)
 * - 유효하지 않은 데이터는 필터링
 */
public class OrderParser implements MapFunction<String, Order> {
    private static final Logger LOG = LoggerFactory.getLogger(OrderParser.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public Order map(String cdcMessage) throws Exception {
        if (cdcMessage == null || cdcMessage.trim().isEmpty()) {
            LOG.debug("Received null or empty CDC message");
            return null;
        }

        try {
            LOG.info("OrderParser - Processing CDC message: {}", cdcMessage.substring(0, Math.min(100, cdcMessage.length())) + "...");
            
            JsonNode message = OBJECT_MAPPER.readTree(cdcMessage);
            
            // CDC 메시지에서 operation 추출
            JsonNode opNode = message.get("op");
            if (opNode == null) {
                LOG.debug("Missing 'op' field in CDC message");
                return null;
            }

            String operation = opNode.asText();
            LOG.info("OrderParser - Operation type: {}", operation);
            
            // INSERT와 UPDATE만 처리 (DELETE는 제외)
            if (!"c".equals(operation) && !"u".equals(operation)) {
                LOG.info("OrderParser - Ignoring operation '{}' - only processing INSERT(c) and UPDATE(u)", operation);
                return null;
            }

            // after 데이터 추출 (INSERT와 UPDATE 모두 after 데이터만 사용)
            JsonNode afterNode = message.get("after");
            if (afterNode == null) {
                LOG.debug("Missing 'after' field in CDC message for operation: {}", operation);
                return null;
            }

            LOG.info("OrderParser - After data: {}", afterNode.toString());

            // Order 객체 생성 - after 데이터를 Order로 직접 역직렬화
            Order order = OBJECT_MAPPER.treeToValue(afterNode, Order.class);
            
            if (order == null) {
                LOG.warn("OrderParser - Failed to deserialize after data to Order object");
                return null;
            }

            LOG.info("OrderParser - Deserialized order: Status={}, User={}, Stock={}, Type={}", 
                order.status, order.userId, order.stockCode, order.type);
            
            
            // 유효성 검사
            if (!order.isValid()) {
                LOG.warn("OrderParser - Invalid order data: {}", order);
                return null;
            }

            LOG.info("OrderParser - Successfully parsed {} operation - Order valid: Status={}, User={}", 
                operation.equals("c") ? "INSERT" : "UPDATE", order.status, order.userId);
            
            return order;

        } catch (Exception e) {
            LOG.error("OrderParser - Failed to parse CDC message: {}", cdcMessage, e);
            return null;
        }
    }
}