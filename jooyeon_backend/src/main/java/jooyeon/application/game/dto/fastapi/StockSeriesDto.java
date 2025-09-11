package jooyeon.application.game.dto.fastapi;

import java.util.List;

public record StockSeriesDto(
        String sector,
        List<DayBarDto> value
) {}
