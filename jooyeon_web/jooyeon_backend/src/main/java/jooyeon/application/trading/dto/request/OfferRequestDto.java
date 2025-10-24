package jooyeon.application.trading.dto.request;

public record OfferRequestDto(
        String stockCode,
        Integer quantity,
        Long price,
        Boolean isMarket
) { }
