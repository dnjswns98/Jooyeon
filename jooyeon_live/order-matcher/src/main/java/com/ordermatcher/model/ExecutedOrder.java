package com.ordermatcher.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.Serializable;
import java.util.UUID;

public class ExecutedOrder implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @JsonProperty("tradeId")
    public UUID tradeId;

    @JsonProperty("offerId")
    public String offerId;

    @JsonProperty("quantity")
    public Integer quantity;

    @JsonProperty("price")
    public Long price;

    public ExecutedOrder() {}

    public ExecutedOrder(UUID tradeId, String offerId, Integer quantity, Long price) {
        this.tradeId = tradeId;
        this.offerId = offerId;
        this.quantity = quantity;
        this.price = price;
    }

    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize ExecutedOrder to JSON", e);
        }
    }

    @Override
    public String toString() {
        return String.format("ExecutedOrder{tradeId=%s, offerId=%s, quantity=%d, price=%d}", 
                tradeId, offerId, quantity, price);
    }
}