package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameHoldings;
import jooyeon.application.game.entity.id.GameHoldingsId;
import jooyeon.application.user.entity.Users;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GameHoldingsRepository extends JpaRepository<GameHoldings, GameHoldingsId> {
    @Query("""
        select h.stock.name, h.quantity, h.totalPrice, h.avgPrice, h.stock.stockCode
        from GameHoldings h
        where h.user.id = :userId
        order by h.stock.stockCode asc
    """)
    List<Object[]> findUserHoldingsRaw(@Param("userId") Long userId);

    @Modifying
    @Query("delete from GameHoldings gh where gh.user = :user")
    void deleteAllByUser(@Param("user") Users user);
}
