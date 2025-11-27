package jooyeon.application.stock.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
public class NewsSearchRequestDto {
    @JsonProperty("stock_code")
    private String stockCode;

    @JsonProperty("max_results")
    private int maxResults;
}