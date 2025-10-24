package jooyeon.application.game.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import jooyeon.application.game.entity.GameNews;

import java.time.LocalDate;

/**
 * 뉴스 조회 API의 응답을 위한 DTO.
 * 유료 뉴스의 경우 content, review, title 필드는 null이 되어 JSON 직렬화 시 제외됩니다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NewsResponseDto(
        Long newsId,
        LocalDate turnDate,
        String title,
        String content,
        String review,
        Integer price,
        GameNews.Status status
) {
    /**
     * GameNews 엔티티를 NewsResponseDto로 변환합니다.
     *
     * @param news   원본 GameNews 엔티티
     * @param isPaid 유료 뉴스 여부
     * @return 변환된 NewsResponseDto
     */
    public static NewsResponseDto from(GameNews news, boolean isPaid, LocalDate turnDate, boolean now) {
        if(now)
        {
            if (isPaid) {
                return new NewsResponseDto(news.getId(), turnDate, null, null, null, news.getPrice(), null);
            } else {
                return new NewsResponseDto(news.getId(), turnDate, news.getTitle(), news.getContent(), null, news.getPrice(), null);
            }
        }
        else {
            return new NewsResponseDto(news.getId(), turnDate, news.getTitle(), news.getContent(), news.getReview(), news.getPrice(), news.getStatus());
        }
    }
}