package jooyeon.application.game.dto.fastapi;

public record DayBarDto(
        long open,
        long close,
        long high,
        long low
) {}
