package jooyeon.application.stock.dto;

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

    private StockInfoResponseDto(Stocks stocks) {
        this.stockCode = stocks.getStockCode();
        this.exchangeCode = stocks.getExchangeCode();
        this.stockStatus = stocks.getStockStatus();
        this.name = stocks.getName();
        this.listDate = stocks.getListDate();
    }

    public static StockInfoResponseDto fromEntity(Stocks stocks) {
        return new StockInfoResponseDto(stocks);
    }
}
