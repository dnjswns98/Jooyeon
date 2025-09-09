package jooyeon.application.game.repository;

import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.entity.GameCharts;
import jooyeon.application.game.entity.id.GameChartsId;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface GameChartsRepository extends JpaRepository<GameCharts, GameChartsId> {

    @Query("""
        select new jooyeon.application.game.dto.response.StockListResponseDto(
          s.stockCode, s.name, gc.open, gc.high, gc.low, gc.close, 0L, 0.0
        )
        from GameCharts gc
        join gc.stock s
        join gc.turn  t
        where t.turnDate = :date
        order by s.stockCode asc
    """)
    List<StockListResponseDto> findStockListAtDate(@Param("date") LocalDate date);

    // 특정 날짜의 (코드, 종가) — 전일 대비 계산용 맵
    @Query("""
        select gc.stock.stockCode, gc.close
        from GameCharts gc
        join gc.turn t
        where t.turnDate = :date
    """)
    List<Object[]> findCloseAtDate(@Param("date") LocalDate date);
}
