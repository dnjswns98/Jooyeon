package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameHoldings;
import jooyeon.application.game.entity.id.GameHoldingsId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface GameHoldingsRepository extends JpaRepository<GameHoldings, GameHoldingsId> {
    @Query("""
        select h.stock.name, h.quantity, h.totalPrice, h.avgPrice, h.stock.stockCode
        from GameHoldings h
        where h.user.id = :userId
        order by h.stock.stockCode asc
    """)
    List<Object[]> findUserHoldingsRaw(Long userId);
}
