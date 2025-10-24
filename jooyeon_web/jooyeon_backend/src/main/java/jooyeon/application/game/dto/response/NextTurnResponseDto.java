package jooyeon.application.game.dto.response;

import java.time.LocalDate;

public record NextTurnResponseDto(
        LocalDate turnDate,
        LocalDate finishedAt
) {}
