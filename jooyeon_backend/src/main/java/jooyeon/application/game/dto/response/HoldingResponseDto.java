package jooyeon.application.game.dto.response;

public record HoldingResponseDto(
        String stockCode,
        String stockName,
        Long quantity,
        Long avgPrice,
        Long diffAmount,
        Double plRate
) { }
