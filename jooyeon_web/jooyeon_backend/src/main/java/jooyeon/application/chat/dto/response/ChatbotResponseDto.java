package jooyeon.application.chat.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatbotResponseDto {

    @JsonProperty("response_type")
    private String responseType;

    private String message;

    @JsonProperty("stock_insight")
    private StockInsightDto stockInsight;

    @JsonProperty("glossary_explanation")
    private GlossaryExplanationDto glossaryExplanation;

    private OrderDto order;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StockInsightDto {
        @JsonProperty("stock_name")
        private String stockName;

        @JsonProperty("stock_code")
        private String stockCode;

        private String sentiment;

        private String reason;

        @JsonProperty("analysis_time")
        private String analysisTime;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GlossaryExplanationDto {
        private String query;
        private String explanation;

        @JsonProperty("source_terms")
        private List<String> sourceTerms;

        private Double confidence;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderDto {
        @JsonProperty("order_type")
        private String orderType;

        @JsonProperty("stock_name")
        private String stockName;

        @JsonProperty("stock_code")
        private String stockCode;

        private Integer price;
        private Integer quantity;
    }
}