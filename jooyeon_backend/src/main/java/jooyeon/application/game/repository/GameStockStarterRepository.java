package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameStocksStarter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface GameStockStarterRepository extends JpaRepository<GameStocksStarter, Long> {

    @Query("""
        select s
        from GameStocksStarter s
        join fetch s.stock st
        order by st.stockCode asc, s.turn asc
    """)
    List<GameStocksStarter> findAllWithStockOrderByCodeAndTurn();
}
