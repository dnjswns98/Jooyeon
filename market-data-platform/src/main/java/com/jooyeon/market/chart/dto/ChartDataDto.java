package com.jooyeon.market.chart.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs for DB Securities chart responses and standardized candle format.
 */
public final class ChartDataDto {

    private ChartDataDto() {}

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ChartResponse {
        @JsonProperty("Out")
        private List<ChartData> output;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ChartData {
        // DB증권 API 응답 필드
        @JsonProperty("Date")
        private String date;              // YYYYMMDD

        @JsonProperty("Hour")
        private String hour;              // HHMMSS (분차트 포함 시)

        @JsonProperty("Oprc")
        private String oprc;              // 시가

        @JsonProperty("Hprc")
        private String hprc;              // 고가

        @JsonProperty("Lprc")
        private String lprc;              // 저가

        @JsonProperty("Prpr")
        private String prpr;              // 현재가/종가

        @JsonProperty("AcmlVol")
        private String acmlVol;           // 거래량
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TickChartData {
        @JsonProperty("stck_cntg_hour")
        private String stckCntgHour;     // HHMMSS

        @JsonProperty("stck_prpr")
        private String stckPrpr;         // 현재가

        @JsonProperty("cntg_vol")
        private String cntgVol;          // 체결수량

        @JsonProperty("cntg_val")
        private String cntgVal;          // 체결대금
    }

    @Data
    public static class StandardCandle {
        private String symbol;
        private String chartType;
        private LocalDateTime timestamp;
        private double open;
        private double high;
        private double low;
        private double close;
        private long volume;
        private long value;
        private LocalDateTime createdAt;
    }
}


