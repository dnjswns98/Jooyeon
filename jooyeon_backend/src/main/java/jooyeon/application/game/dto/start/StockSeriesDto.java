package jooyeon.application.game.dto.start;

import java.util.List;

public record StockSeriesDto(
        String sector,
        List<DayBarDto> value
) {}
