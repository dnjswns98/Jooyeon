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

    @Query("""
        select h.stock.name,
               h.quantity,
               h.totalPrice,
               h.avgPrice,
               h.stock.stockCode
        from GameHoldings h
        where h.user.userId = :uid
          and (
               :k = ''
               or h.stock.stockCode like concat(:k, '%')
               or lower(h.stock.name) like lower(concat(:k, '%'))
               or lower(h.stock.name) like lower(concat('%', :k, '%'))
          )
        order by
          case
            when h.stock.stockCode = :k then 1
            when h.stock.stockCode like concat(:k, '%') then 2
            when lower(h.stock.name) like lower(concat(:k, '%')) then 3
            when lower(h.stock.name) like lower(concat('%', :k, '%')) then 4
            else 5
          end,
          h.stock.name asc
        """)
    List<Object[]> findUserHoldingsRaw(@Param("uid") Long userId,
                                       @Param("k") String keywordNormalized);
}
