package jooyeon.application.trading.dto.response;

import jooyeon.application.trading.entity.Offer;

import java.time.LocalDateTime;
import java.util.UUID;

public record TradeResponseDto(
        UUID tradeId,
        UUID offerId,
        Offer.OfferType type,
        String name,
        String stockCode,
        Integer quantity,
        Long price,
        LocalDateTime createdAt
) {}