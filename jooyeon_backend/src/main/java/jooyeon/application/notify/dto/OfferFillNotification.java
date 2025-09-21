package jooyeon.application.notify.dto;

import jooyeon.application.trading.entity.Offer.OfferStatus;

public record OfferFillNotification(
        Long orderId,
        OfferStatus status
) {}
