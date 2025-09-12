package jooyeon.application.game.dto.response;

import java.time.LocalDate;

public record ChartDataResponseDto(
        LocalDate date,
        long open,
        long high,
        long low,
        long close
) {}
