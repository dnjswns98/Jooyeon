package com.ordermatcher.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;

public class Trade implements Serializable {
    private static final long serialVersionUID = 1L;

    @JsonProperty("symbol") // 종목코드
    public String symbol;

    @JsonProperty("ts") // 타임스탬프
    public Long ts; // epoch ms (KST)

    @JsonProperty("price") // 가격
    public Long price;

    @JsonProperty("volume") // 체결갯수
    public Long volume;

    @JsonProperty("side") // B : Buy, S : Sell, U : Undefined
    public String side; // "B"/"S"/"U"

    @JsonProperty("changePercent")
    public String changePercent;

    @JsonProperty("change")
    public Long change;

    public Trade() {}

    public Trade(String symbol, Long ts, Long price, Long volume, String side, String changePercent, Long change) {
        this.symbol = symbol;
        this.ts = ts;
        this.price = price;
        this.volume = volume;
        this.side = side;
        this.changePercent = changePercent;
        this.change = change;
    }

    public boolean isBuyTrade() {
        return "B".equals(side);
    }

    public boolean isSellTrade() {
        return "S".equals(side);
    }

    public boolean isValidTrade() {
        return symbol != null && !symbol.trim().isEmpty() &&
               ts != null && ts > 0 &&
               price != null && price > 0 &&
               volume != null && volume > 0 &&
               side != null && (isBuyTrade() || isSellTrade());
    }

    @Override
    public String toString() {
        return String.format("Trade{symbol='%s', ts=%d, price=%d, volume=%d, side='%s'}", 
                symbol, ts, price, volume, side);
    }
}