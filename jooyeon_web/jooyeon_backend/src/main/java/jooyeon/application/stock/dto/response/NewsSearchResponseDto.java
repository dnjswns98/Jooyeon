package jooyeon.application.stock.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
public class NewsSearchResponseDto {
    @JsonProperty("company_name")
    private String companyName;

    @JsonProperty("from_cache")
    private boolean fromCache;

    @JsonProperty("news_items")
    private List<NewsItemDto> newsItems;

    @JsonProperty("total_count")
    private int totalCount;
}
