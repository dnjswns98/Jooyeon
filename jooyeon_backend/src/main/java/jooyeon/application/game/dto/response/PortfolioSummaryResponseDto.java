package jooyeon.application.game.dto.response;

public record PortfolioSummaryResponseDto(
        Double profitRate,   // 수익률(%)
        Long evalProfit,     // 평가손익
        Long holdingsValue,  // 잔고평가
        Long seedMoney,      // 시드머니
        Long availableCash,  // 주문가능
        Long estimatedAsset  // 추정자산 = holdingsValue + availableCash
) { }
