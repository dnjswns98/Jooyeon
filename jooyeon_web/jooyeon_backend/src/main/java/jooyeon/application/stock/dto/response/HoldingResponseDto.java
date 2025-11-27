package jooyeon.application.stock.dto.response;

import java.time.LocalDate;

public record HoldingResponseDto(
        String stockCode,
        String stockName,
        Integer quantity,
        Long avgPrice,
        Long totalPrice,
        LocalDate listDate
) {}
