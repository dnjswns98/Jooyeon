package jooyeon.application.game.dto.response;

public record HoldingResponseDto(
        String stockCode,
        String stockName,
        Long curPrice,
        Long quantity,
        Long totalPrice,
        Long avgPrice,
        Long diffAmount,
        Double plRate
) { }
