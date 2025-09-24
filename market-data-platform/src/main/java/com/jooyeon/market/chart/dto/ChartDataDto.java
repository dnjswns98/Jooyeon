package com.jooyeon.market.chart.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DB증권 차트 응답 DTO 및 표준 캔들 모델
 */
public class ChartDataDto {

    /**
     * 차트 API 최상위 응답
     * Out: 캔들 배열, rsp_cd/rsp_msg: 상태
     */
    @Data
    public static class ChartResponse {
        @JsonProperty("Out")
        private List<ChartData> output;

        @JsonProperty("rsp_cd")
        private String rspCd;

        @JsonProperty("rsp_msg")
        private String rspMsg;
    }

    /**
     * DB증권 차트 원본 한 건 (문자열 필드)
     */
    @Data
    public static class ChartData {
        @JsonProperty("Date")
        private String date;    // YYYYMMDD

        @JsonProperty("Hour")
        private String hour;    // HHMMSS (분/틱)

        @JsonProperty("Oprc")
        private String oprc;    // 시가

        @JsonProperty("Hprc")
        private String hprc;    // 고가

        @JsonProperty("Lprc")
        private String lprc;    // 저가

        @JsonProperty("Prpr")
        private String prpr;    // 종가

        @JsonProperty("AcmlVol")
        private String acmlVol; // 거래량

        // 분/일/주 등에서 제공되는 체결 거래량(건별 누적 아님)
        @JsonProperty("CntgVol")
        private String cntgVol;
    }

    /**
     * 틱 원본 데이터(실시간/과거 틱 변환용) - 필요 최소 필드만 정의
     */
    @Data
    public static class TickChartData {
        // 체결시각 HHMMSS
        @JsonProperty("stck_cntg_hour")
        private String stckCntgHour;

        // 체결가
        @JsonProperty("stck_prpr")
        private String stckPrpr;

        // 체결수량
        @JsonProperty("cntg_vol")
        private String cntgVol;

        // 체결거래대금
        @JsonProperty("cntg_val")
        private String cntgVal;
    }

    /**
     * 애플리케이션 공통 표준 캔들 모델
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class StandardCandle {
        private String symbol;
        @JsonAlias("timeframe")
        private String chartType;        // "1m"/"60m"/"D"/"W"/"M"/"Y"/"1s"
        private LocalDateTime timestamp; // KST 기준으로 저장

        // 정수형 가격(필요 시 스케일 적용 전제)
        private long open;
        private long high;
        private long low;
        private long close;

        private long volume;            // 거래량
        private long value;             // 거래대금(미제공 시 0)

        // Flink/저장 스키마 호환을 위한 메타 필드
        private Long windowStart;       // nullable
        private Long windowEnd;         // nullable
        private Boolean isFinal;        // nullable
        private Long wm;                // nullable

        private LocalDateTime createdAt;

        // Jackson이 과거 double 값을 역직렬화할 때를 위한 보조 setter들
        public void setOpen(Double v) { this.open = v == null ? 0L : Math.round(v); }
        public void setHigh(Double v) { this.high = v == null ? 0L : Math.round(v); }
        public void setLow(Double v) { this.low = v == null ? 0L : Math.round(v); }
        public void setClose(Double v) { this.close = v == null ? 0L : Math.round(v); }

        // 명시적 long 세터 (Lombok가 동일 시그니처를 생성하지 않도록 보장)
        public void setOpen(long v) { this.open = v; }
        public void setHigh(long v) { this.high = v; }
        public void setLow(long v) { this.low = v; }
        public void setClose(long v) { this.close = v; }
    }
}



