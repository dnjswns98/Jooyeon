package jooyeon.application.notify.dto;

import jooyeon.application.trading.entity.Offer.OfferStatus;
import jooyeon.application.trading.entity.Offer.OfferType;

import java.util.UUID;

public record OfferFillNotification(
        UUID offerId,
        OfferType type,
        String name,
        Integer quantity,
        OfferStatus status
) {}
