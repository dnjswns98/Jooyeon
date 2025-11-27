package jooyeon.application.stock.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class FastApiNewsSearchRequestDto {
    @JsonProperty("company_name")
    private String companyName;

    @JsonProperty("max_results")
    private int maxResults;
}
