package jooyeon.application.game.repository;

import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.entity.GameCharts;
import jooyeon.application.game.entity.id.GameChartsId;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface GameChartsRepository extends JpaRepository<GameCharts, GameChartsId> {

    @Query("""
        select new jooyeon.application.game.dto.response.StockListResponseDto(
          gc.stock.stockCode, gc.stock.name, gc.open, gc.high, gc.low, gc.close, 0L, 0.0
        )
        from GameCharts gc
        where gc.turn.user.id = :userId
        and gc.turn.turnDate = :date
        order by gc.stock.stockCode asc
    """)
    List<StockListResponseDto> findStockListByDateAndUserId(LocalDate date, Long userId);

    @Query("""
        select gc.stock.stockCode, gc.close
        from GameCharts gc
        where gc.turn.user.id = :userId
        and gc.turn.turnDate = :date
    """)
    List<Object[]> findCloseByDateAndUserId(LocalDate date, Long userId);
    
    @Query("""
    		select gc.close
    		from GameCharts gc
    		Where gc.turn.user.id = :userId
    		and gc.turn.turnDate= :date
    		and gc.stock.stockCode = :stockCode
    		""")
    Optional<GameCharts> findByTurn_UserIdAndTurn_TurnDateAndStock_StockCode(Long userId, LocalDate date, String stockCode);

    @Query("""
        select s.stockCode, gc.close
        from GameCharts gc
        join gc.turn t
        join gc.stock s
        where t.turnDate = :date
          and s.stockCode in :codes
    """)
    List<Object[]> findCloseByDateAndCodes(LocalDate date, List<String> codes);
}
