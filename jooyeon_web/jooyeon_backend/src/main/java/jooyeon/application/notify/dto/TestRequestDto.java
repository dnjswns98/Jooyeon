package jooyeon.application.notify.dto;

import jooyeon.application.trading.entity.Offer;

import java.util.UUID;

public record TestRequestDto(Long userId,
                             UUID offerId,
                             Offer.OfferType type,
                             Offer.OfferStatus status,
                             String name,
                             Integer quantity
) { }
