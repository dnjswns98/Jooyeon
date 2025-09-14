package jooyeon.application.game.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import jooyeon.application.game.entity.GameNews;

/**
 * 뉴스 조회 API의 응답을 위한 DTO.
 * 유료 뉴스의 경우 content, review, title 필드는 null이 되어 JSON 직렬화 시 제외됩니다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record NewsResponseDto(
        Long newsId,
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
    public static NewsResponseDto from(GameNews news, boolean isPaid) {
        if (isPaid) {
            // 유료 뉴스: ID, 가격, 상태 정보만 포함
            return new NewsResponseDto(news.getId(), null, null, null, news.getPrice(), news.getStatus());
        } else {
            // 무료 뉴스: 모든 정보 포함
            return new NewsResponseDto(news.getId(), news.getTitle(), news.getContent(), news.getReview(), news.getPrice(), news.getStatus());
        }
    }
}
