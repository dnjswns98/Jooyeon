package jooyeon.application.chat.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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
    private String glossaryExplanation;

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
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSSSS")
        private LocalDateTime analysisTime;
    }
}
