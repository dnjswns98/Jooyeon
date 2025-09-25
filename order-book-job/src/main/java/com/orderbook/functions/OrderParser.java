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
 * 처리 규칙 (UPDATE가 DELETE + INSERT로 표현되는 경우):
 * - INSERT (op="c", status="OPEN") → 'after' 데이터에서 신규 주문 Order 생성
 * - UPDATE (op="d" + op="c", status="CANCELLED") → op="c"인 메시지의 'after' 데이터를 주문 취소 Order로 생성
 * - DELETE (op="d") → 단독 "d" 이벤트는 필터링 (무시)
 * - 유효하지 않은 데이터는 필터링
 */
public class OrderParser implements MapFunction<String, Order> {
    private static final Logger LOG = LoggerFactory.getLogger(OrderParser.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public Order map(String cdcMessage) throws Exception {
        if (cdcMessage == null || cdcMessage.trim().isEmpty()) {
            LOG.debug("Received null or empty CDC message, filtering out.");
            return null;
        }

        try {
            LOG.info("OrderParser - Processing CDC message: {}", cdcMessage.substring(0, Math.min(100, cdcMessage.length())) + "...");

            JsonNode message = OBJECT_MAPPER.readTree(cdcMessage);

            JsonNode opNode = message.get("op");
            // op값에 아무것도 없는 경우
            if (opNode == null) {
                LOG.warn("Missing 'op' field in CDC message, filtering out: {}", cdcMessage);
                return null;
            }

            String operation = opNode.asText();
            LOG.info("OrderParser - Operation type: {}", operation);
            // insert를 해서 생긴 c와 CANCELLED해서 생긴 c 처리
            if (!"c".equals(operation)) {
                LOG.info("OrderParser - Ignoring operation '{}' as it is not 'c' (CREATE).", operation);
                return null;
            }
            // op가 "c" 값인경우는 모두 after에 들어온다
            JsonNode dataNode = message.get("after");
            if (dataNode == null || dataNode.isNull()) {
                LOG.warn("Missing or null 'after' field for 'c' operation, filtering out.");
                return null;
            }

            LOG.info("OrderParser - Data to process ('after' field): {}", dataNode.toString());

            Order order = OBJECT_MAPPER.treeToValue(dataNode, Order.class);

            if (order == null) {
                LOG.warn("OrderParser - Failed to deserialize 'after' data to Order object.");
                return null;
            }
            
            // --- 에러 수정 부분 ---
            // getter 대신 public 필드에 직접 접근합니다.
            String status = order.status;
            LOG.info("OrderParser - Parsed order status: {}", status);
            
            if (!order.isValid()) {
                LOG.warn("OrderParser - Invalid order data, filtering out: {}", order);
                return null;
            }

            // --- 에러 수정 부분 ---
            // getter 대신 public 필드에 직접 접근합니다.
            LOG.info("OrderParser - Successfully parsed 'c' operation. Order: [Status={}, User={}, Stock={}]",
                order.status, order.userId, order.stockCode);
            return order;

        } catch (Exception e) {
            LOG.error("OrderParser - Failed to parse CDC message, filtering out. Message: {}", cdcMessage, e);
            return null;
        }
    }
}