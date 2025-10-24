package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameStocksStarter;
import jooyeon.application.game.repository.projection.RangeBar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface GameStockStarterRepository extends JpaRepository<GameStocksStarter, Long> {

    @Query("""
        select st.stockCode as code,
               st.sector    as sector,
               st.name      as name,
               s.open       as open,
               s.close      as close,
               s.high       as high,
               s.low        as low
        from GameStocksStarter s
        join s.stock st
        order by st.stockCode asc, s.turn asc
    """)
    List<RangeBar> findAllWithStockOrderByCodeAndTurn();
}
