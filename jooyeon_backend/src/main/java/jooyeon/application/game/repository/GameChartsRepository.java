package jooyeon.application.game.repository;

import jooyeon.application.game.dto.response.ChartDataResponseDto;
import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.entity.GameCharts;
import jooyeon.application.game.entity.GameStocks;
import jooyeon.application.game.entity.id.GameChartsId;
import jooyeon.application.game.repository.projection.RangeBar;
import jooyeon.application.user.entity.Users;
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
    List<StockListResponseDto> findStockListByDateAndUserId(@Param("date") LocalDate date,@Param("userId") Long userId);

    @Query("""
        select gc.stock.stockCode, gc.close
        from GameCharts gc
        where gc.turn.user.id = :userId
        and gc.turn.turnDate = :date
    """)
    List<Object[]> findCloseByDateAndUserId(@Param("date") LocalDate date, @Param("userId") Long userId);
    
    @Query("""
    		select gc
    		from GameCharts gc
    		Where gc.turn.user.id = :userId
    		and gc.turn.turnDate= :date
    		and gc.stock.stockCode = :stockCode
    		""")
    Optional<GameCharts> findByTurn_UserIdAndTurn_TurnDateAndStock_StockCode(@Param("userId") Long userId,
                                                                             @Param("date") LocalDate date,
                                                                             @Param("stockCode") String stockCode);

    @Query("""
        select s.stockCode, gc.close
        from GameCharts gc
          join gc.stock s
          join gc.turn  t
        where t.user.userId = :uid
          and t.turnDate = :date
          and (:codes is null or s.stockCode in :codes)
        """)
    List<Object[]> findCloseByDateAndUserIdAndCodes(@Param("date") LocalDate date,
                                            @Param("uid") Long userId,
                                            @Param("codes") List<String> codes);

    @Query("""
        select s.stockCode, gc.close
        from GameCharts gc
          join gc.stock s
          join gc.turn  t
        where t.user.userId = :uid
          and t.turnDate = :date
          and (:codes is null or s.stockCode in :codes)
        """)
    List<Object[]> findCloseByDateAndUserIdAndCodes(@Param("date") LocalDate date,
                                            @Param("uid") Long userId,
                                            @Param("codes") List<String> codes);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query(value = """
        INSERT INTO game_charts (`turn_id`,`stock_code`,`open`,`close`,`high`,`low`)
        VALUES (?1, ?2, ?3, ?4, ?5, ?6)
        ON DUPLICATE KEY UPDATE
          `open`  = VALUES(`open`),
          `close` = VALUES(`close`),
          `high`  = VALUES(`high`),
          `low`   = VALUES(`low`)
        """, nativeQuery = true)
    void insert(@Param("turnId") Long turnId, @Param("stockCode") String stockCode, @Param("open") long open, @Param("close") long close, @Param("high") long high, @Param("low") long low);

    @Modifying
    @Query(value = """
        DELETE gc
        FROM game_charts gc
        JOIN turns t ON gc.turn_id = t.turn_id
        WHERE t.user_id = :userId
        """, nativeQuery = true)
    void deleteAllByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("""
        DELETE FROM GameCharts gc
        WHERE gc.turn.user.id = :userId
        AND gc.turn.turnDate = :date
    """)
    void deleteByUserIdAndDate(@Param("userId") Long userId, @Param("date") LocalDate date);

    @Query("""
        select s.stockCode as code,
               s.sector    as sector,
               s.name      as name,
               gc.open     as open,
               gc.close    as close,
               gc.high     as high,
               gc.low      as low
        from GameCharts gc
        join gc.turn t
        join gc.stock s
        where t.user = :user
          and t.turnDate between :start and :end
        order by s.stockCode asc, t.turnDate asc
    """)
    List<RangeBar> findBarsByUserAndDateRange(@Param("user") Users user,
                                              @Param("start") LocalDate start,
                                              @Param("end") LocalDate end);
    
    
    // 기간별 차트 데이터를 조회
    @Query("""
            select new jooyeon.application.game.dto.response.ChartDataResponseDto(
                t.turnDate, gc.open, gc.high, gc.low, gc.close
            )
            from GameCharts gc
            join gc.turn t
            where t.user.id = :userId
              and gc.stock.stockCode = :stockCode
              and t.turnDate between :startDate and :endDate
            order by t.turnDate asc
        """)
        List<ChartDataResponseDto> findChartData(
            @Param("userId") Long userId,
            @Param("stockCode") String stockCode,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
        );
    
}
