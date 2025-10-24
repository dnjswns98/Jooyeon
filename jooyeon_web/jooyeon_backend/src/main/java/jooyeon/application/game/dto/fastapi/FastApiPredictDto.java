package jooyeon.application.game.dto.fastapi;

import java.util.Map;

public record FastApiPredictDto(
        Long news,
        Map<String, StockSeriesDto> stock
) {}
