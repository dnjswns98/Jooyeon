package jooyeon.application.game.repository;

import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.entity.GameCharts;
import jooyeon.application.game.entity.id.GameChartsId;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GameChartsRepository extends JpaRepository<GameCharts, GameChartsId> {

    @Query("""
        select new jooyeon.application.game.dto.response.StockListResponseDto(
          s.stockCode, s.name, gc.open, gc.high, gc.low, gc.close
        )
        from GameCharts gc
        join gc.stock s
        where gc.id.turnId = :turnId
        order by s.stockCode asc
    """)
    List<StockListResponseDto> findStockListAtTurn(@Param("turnId") Long turnId);
}
