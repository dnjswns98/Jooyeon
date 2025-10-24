package jooyeon.application.stock.repository;

import jooyeon.application.stock.entity.Stocks;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockRepository extends JpaRepository<Stocks, String> {
    Stocks findByStockCode(String stockCode);

    // 키워드(이름/코드) 검색 + 선택적 필터(거래소/상태)
    @Query("""
        select s from Stocks s
        where (
            :q is null
            or s.stockCode like concat('%', :q, '%')
            or s.name like concat('%', :q, '%')
        )
        and (:exchange is null or s.exchangeCode = :exchange)
        and (:status is null or s.stockStatus = :status)
        """)
    Page<Stocks> searchStocks(
            @Param("q") String query,
            @Param("exchange") Stocks.ExchangeCode exchange,
            @Param("status") Stocks.StockStatus status,
            Pageable pageable
    );
}
