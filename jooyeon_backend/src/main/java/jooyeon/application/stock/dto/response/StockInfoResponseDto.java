package jooyeon.application.stock.dto.response;

import jooyeon.application.stock.entity.Stocks;
import jooyeon.application.stock.entity.Stocks.StockStatus;
import jooyeon.application.stock.entity.Stocks.ExchangeCode;
import lombok.Getter;

import java.time.LocalDate;

@Getter
public class StockInfoResponseDto {

    private final String stockCode;
    private final String name;
    private final LocalDate listDate;
    private final StockStatus stockStatus;
    private final ExchangeCode exchangeCode;
    private final String companyCode;
    private final Long marketCap;
    private final Integer lastPrice;

    private StockInfoResponseDto(Stocks stocks) {
        this.stockCode = stocks.getStockCode();
        this.exchangeCode = stocks.getExchangeCode();
        this.stockStatus = stocks.getStockStatus();
        this.name = stocks.getName();
        this.listDate = stocks.getListDate();
        this.companyCode = stocks.getCompanyCode();
        this.marketCap = stocks.getMarketCap();
        this.lastPrice = stocks.getLastPrice();
    }

    public static StockInfoResponseDto fromEntity(Stocks stocks) {
        return new StockInfoResponseDto(stocks);
    }
}
