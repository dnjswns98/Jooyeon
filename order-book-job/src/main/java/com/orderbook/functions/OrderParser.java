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
 * - DELETE (op="d") → before 데이터에서 Order 생성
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
            if (!"c".equals(operation) && !"d".equals(operation)) {
                LOG.info("OrderParser - Ignoring operation '{}' - only processing INSERT(c) and DELETED(d)", operation);
                return null;
            }

            
            JsonNode dataNode;
            
            // CDC operation 타입에 따라 어떤 데이터를 사용할지 결정한다
            if ("d".equals(operation)) {
                /**
                    {
                        "before": {
                            "offer_id": "0cAE4pjkEfCEr/4Tjkdg7A==",
                            "user_id": 25,
                            "stock_code": "000050",
                            "type": "BUY",
                            "status": "OPEN",
                            "price": 90000,
                            "quantity": 60,
                            "created_at": "2025-09-24 01:21:38"
                        },
                        "after": null,
                        "op": "d"
                    }
                */
                // DELETE 연산의 경우: 삭제된 기존 데이터를 가져온다
                // CDC DELETE 메시지는 "before" 필드에 삭제되기 전의 원본 데이터를 담고 있음
                // "after" 필드는 null (삭제 후에는 데이터가 없음)
                dataNode = message.get("before");

                if (dataNode == null) {
                    LOG.debug("Missing 'before' field in CDC message for DELETE operation");
                    return null;
                }
                LOG.info("OrderParser - Before data (DELETE) : {}", dataNode.toString());
            }
            else {
                /**
                * 
                {
                    "before": null,
                    "after": {
                        "offer_id": "iBgG+pjeEfCEr/4Tjkdg7A==",
                        "user_id": 16,
                        "stock_code": "000270",
                        "type": "SELL",
                        "status": "OPEN",
                        "price": 88500,
                        "quantity": 40,
                        "created_at": "2025-09-24 00:36:38"
                    },
                    "op": "c"
                }
                 * 
                 */
                // INSERT 연산의 경우: 새로 생성된 데이터를 가져와야한다.
                // CDC INSERT 메시지는 "after" 필드에 새로 생성된 데이터를 담고 있다.
                // 'before' 필드는  null이다 (생성 전에는 데이터가 없으므로)
                dataNode = message.get("after");

                if (dataNode == null) {
                    // after 데이터가 없으면 생성된 내용을 알 수 없으므로 처리 불가능하다
                    LOG.debug("Missing 'after' field in CDC message for operation {}", operation);
                    return null;
                }
            }

            LOG.info("OrderParser - Data: {}", dataNode.toString());

            // Order 객체 생성 - after 데이터를 Order로 직접 역직렬화
            Order order = OBJECT_MAPPER.treeToValue(dataNode, Order.class);
            
            if (order == null) {
                LOG.warn("OrderParser - Failed to deserialize after data to Order object");
                return null;
            }
            if ("d".equals(operation)) {
                order.status = "DELETED";
                LOG.info("OrderParser - Set status to DELETED for DELETE operation");
            }

            LOG.info("OrderParser - Deserialized order: Status={}, User={}, Stock={}, Type={}", 
                order.status, order.userId, order.stockCode, order.type);
            
            
            // 유효성 검사
            if (!order.isValid()) {
                LOG.warn("OrderParser - Invalid order data: {}", order);
                return null;
            }

            LOG.info("OrderParser - Successfully parsed {} operation - Order valid: Status={}, User={}", 
                operation.equals("c") ? "INSERT" : "DELETE", order.status, order.userId);
            return order;

        } catch (Exception e) {
            LOG.error("OrderParser - Failed to parse CDC message: {}", cdcMessage, e);
            return null;
        }
    }
}