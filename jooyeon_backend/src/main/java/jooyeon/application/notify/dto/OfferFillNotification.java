package jooyeon.application.notify.dto;

import jooyeon.application.trading.entity.Offer.OfferStatus;

import java.util.UUID;

public record OfferFillNotification(
        UUID offerId,
        OfferStatus status
) {}
