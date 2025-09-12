package jooyeon.application.stock.repository;

import jooyeon.application.stock.entity.Stocks;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockRepository extends JpaRepository<Stocks, String> {
    Stocks findByStockCode(String stockCode);
}
