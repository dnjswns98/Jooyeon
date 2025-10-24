package jooyeon.application.stock.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Getter
@NoArgsConstructor
public class NewsItemDto {
    private String description;
    @JsonProperty("image_url")
    private String imageUrl;
    private String link;
    private OffsetDateTime pubDate;
    private String sentiment;
    private String title;
}
