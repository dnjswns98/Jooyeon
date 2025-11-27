package jooyeon.application.game.dto.fastapi;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;

import java.util.List;
import java.util.Map;

@JsonInclude(Include.ALWAYS)
public record FastApiStartDto(
        List<Long> news,
        Map<String, StockSeriesDto> stock
) {}
