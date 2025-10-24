package jooyeon.application.game.dto.response;

public record StockListResponseDto(
        String stockCode,
        String stockName,
        Long openPrice,
        Long highPrice,
        Long lowPrice,
        Long closePrice,
        Long changePrice,
        Double changeRate
) { }
