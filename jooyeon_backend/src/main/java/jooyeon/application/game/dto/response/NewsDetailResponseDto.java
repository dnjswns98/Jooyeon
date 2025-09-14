package jooyeon.application.game.dto.response;

import jooyeon.application.game.entity.GameNews;

public record NewsDetailResponseDto(
        Long newsId,
        String title,
        String content,
        String review,
        GameNews.Status status
) {
    public static NewsDetailResponseDto from(GameNews news, boolean detail) {
        return new NewsDetailResponseDto(
                news.getId(),
                news.getTitle(),
                news.getContent(),
                detail ? news.getReview() : null,
                detail ? news.getStatus() : null
        );
    }
}
