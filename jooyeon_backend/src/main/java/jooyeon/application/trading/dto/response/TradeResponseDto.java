package jooyeon.application.trading.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public record TradeResponseDto(
        UUID tradeId,
        UUID offerId,
        String stockCode,
        Integer quantity,
        Long price,
        LocalDateTime createdAt
) {}