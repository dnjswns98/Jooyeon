package com.orderbook;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.Serializable;
import java.util.Objects;

/**
 * Flink-cdc에서 데이터를 받아와서 Order 객체를 만들어온다.
 * Order POJO - Flink 직렬화 최적화를 위해 POJO 규칙 준수
 *
 * Flink POJO 조건:
 * 1. public 클래스이고 standalone (non-static inner class 아님)
 * 2. public no-argument 생성자 존재
 * 3. 모든 필드가 public이거나 public getter/setter 존재
 * 4. Serializable 구현 (Flink 클러스터 환경에서 권장)
 */
@JsonIgnoreProperties(ignoreUnknown = true) // CDC 스키마 변경에 대한 유연성
public class Order implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    // 모든 필드를 public으로 선언 (Flink 최적화)
    @JsonProperty("offer_id")
    public String offerId;

    @JsonProperty("user_id")
    public Long userId;

    @JsonProperty("stock_code")
    public String stockCode;

    @JsonProperty("type") 
    public String type; // BUY(구매), SELL(판매)

    // OPEN, DELETED, CANCELLED, FILLED, PARTIALLY_FILLED
    // cdc에서 INSERT가 들어오면 OPEN이 됨
    // update를 하게 되면 DELETED가 됨
    // 초기화를 진행하게 되면 DELETED가 됨
    @JsonProperty("status")
    public String status; 
    
    @JsonProperty("price")
    public Long price;

    @JsonProperty("quantity")
    public Long quantity;

    @JsonProperty("created_at")
    public String createdAt;

    // 필수: public no-argument 생성자
    public Order() {
    }

    // 편의를 위한 전체 생성자
    public Order(String offerId, Long userId, String stockCode, String type,
                 String status, Long price, Long quantity, String createdAt) {
        this.offerId = offerId;
        this.userId = userId;
        this.stockCode = stockCode;
        this.type = type;
        this.status = status;
        this.price = price;
        this.quantity = quantity;
        this.createdAt = createdAt;
    }

    // 비즈니스 로직 헬퍼 메서드들
    public boolean isBuyOrder() {
        return "BUY".equalsIgnoreCase(type);
    }

    public boolean isSellOrder() {
        return "SELL".equalsIgnoreCase(type);
    }

    public boolean isOpenOrder() {
        return "OPEN".equalsIgnoreCase(status);
    }

    public boolean isCancelledOrder() {
        return "CANCELLED".equalsIgnoreCase(status);
    }

    // Redis 키 생성 헬퍼 메서드들
    public String getOrderBookKey() {
        return String.format("orderbook:%s:%s", stockCode, type.toLowerCase());
    }

    public String getUserOrderKey() {
        return String.format("user_orders:%d", userId);
    }

    public String getStockOrderKey() {
        return String.format("stock_orders:%s", stockCode);
    }

    // JSON 직렬화 헬퍼 메서드
    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize Order to JSON", e);
        }
    }

    // JSON 역직렬화 헬퍼 메서드
    public static Order fromJson(String json) {
        try {
            return MAPPER.readValue(json, Order.class);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to deserialize Order from JSON: " + json, e);
        }
    }

    // 유효성 검사 메서드
    public boolean isValid() {
        return offerId != null && !offerId.trim().isEmpty() &&
               userId != null && userId > 0 &&
               stockCode != null && !stockCode.trim().isEmpty() &&
               type != null && (isBuyOrder() || isSellOrder()) &&
               status != null && !status.trim().isEmpty() &&
               price != null && price > 0 &&
               quantity != null && quantity > 0 &&
               createdAt != null && !createdAt.trim().isEmpty();
    }

    @Override
    public String toString() {
        return String.format("Order{offerId='%s', userId=%d, stockCode='%s', type='%s', status='%s', price=%d, quantity=%d, createdAt='%s'}",
                offerId, userId, stockCode, type, status, price, quantity, createdAt);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Order order = (Order) obj;
        return Objects.equals(offerId, order.offerId);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(offerId);
    }

    // Flink 직렬화를 위한 깊은 복사 메서드
    public Order copy() {
        return new Order(offerId, userId, stockCode, type, status, price, quantity, createdAt);
    }
}