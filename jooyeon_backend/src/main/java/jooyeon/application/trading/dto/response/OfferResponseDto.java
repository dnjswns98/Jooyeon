package jooyeon.application.trading.dto.response;

import jooyeon.application.trading.entity.Offer;

import java.time.LocalDateTime;
import java.util.UUID;

public record OfferResponseDto(
        UUID offerId,
        String stockCode,
        String name,
        Offer.OfferType type,
        Offer.OfferStatus status,
        Integer quantity,
        Long price,
        Integer traded,
        Integer notTraded,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Boolean isMarket
) {}
