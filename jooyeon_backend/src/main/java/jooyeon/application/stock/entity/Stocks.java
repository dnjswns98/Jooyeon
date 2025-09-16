package jooyeon.application.stock.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "stocks")
@Getter
@NoArgsConstructor
public class Stocks {

    @Id
    @Column(name = "stock_code")
    private String stockCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "exchange_code")
    private ExchangeCode exchangeCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", columnDefinition = "varchar(10) default 'ACTIVE'")
    private StockStatus stockStatus = StockStatus.ACTIVE;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "list_date")
    private LocalDate listDate;

    public enum ExchangeCode {
        KOSPI, KOSDAQ
    }

    public enum StockStatus {
        ACTIVE, HALTED, DELISTED
    }
}
