package jooyeon.application.game.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import jooyeon.application.game.entity.GameNews;

import java.time.LocalDate;

/**
 * 현재 턴 뉴스 조회 API의 응답을 위한 DTO.
 * NewsResponseDto와 유사하나, review와 status 필드를 포함하지 않습니다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CurrentTurnNewsResponseDto(
        Long newsId,
        LocalDate turnDate,
        String title,
        String content,
        Integer price
) {
    public static CurrentTurnNewsResponseDto from(GameNews news, boolean isPaid, LocalDate turnDate) {
        if (isPaid) {
            return new CurrentTurnNewsResponseDto(news.getId(), turnDate, null, null, news.getPrice());
        } else {
            return new CurrentTurnNewsResponseDto(news.getId(), turnDate, news.getTitle(), news.getContent(), news.getPrice());
        }
    }
}
