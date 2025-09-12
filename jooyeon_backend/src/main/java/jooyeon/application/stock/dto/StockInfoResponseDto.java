package jooyeon.application.stock.dto;

import jooyeon.application.stock.entity.ExchangeCode;
import jooyeon.application.stock.entity.StockStatus;
import jooyeon.application.stock.entity.Stocks;
import lombok.Getter;

import java.time.LocalDate;

@Getter
public class StockInfoResponseDto {

    private final String stockCode;
    private final ExchangeCode exchangeCode;
    private final StockStatus stockStatus;
    private final String name;
    private final LocalDate listDate;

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
