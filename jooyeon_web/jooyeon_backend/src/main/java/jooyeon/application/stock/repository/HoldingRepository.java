package jooyeon.application.stock.repository;

import jakarta.persistence.LockModeType;
import jooyeon.application.stock.dto.response.HoldingResponseDto;
import jooyeon.application.stock.entity.Holding;
import jooyeon.application.stock.entity.id.HoldingId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, HoldingId> {
    Optional<Holding> findByUser_UserIdAndStock_StockCode(Long userId, String stockCode);

    @Query("""
        select new jooyeon.application.stock.dto.response.HoldingResponseDto(
            s.stockCode,
            s.name,
            h.quantity,
            h.avgPrice,
            h.totalPrice,
            s.listDate
        )
        from Holding h
        join h.stock s
        where h.user.userId = :userId
        """)
    Page<HoldingResponseDto> findHoldingsByUser(
            @Param("userId") Long userId,
            Pageable pageable
    );

    @Query(
            value = """
            select new jooyeon.application.stock.dto.response.HoldingResponseDto(
                s.stockCode,
                s.name,
                h.quantity,
                h.avgPrice,
                h.totalPrice,
                s.listDate
            )
            from Holding h
            join h.stock s
            where h.user.userId = :userId
              and (
                    :q is null
                 or s.stockCode like concat('%', :q, '%')
                 or s.name      like concat('%', :q, '%')
              )
            """,
            countQuery = """
            select count(h)
            from Holding h
            join h.stock s
            where h.user.userId = :userId
              and (
                    :q is null
                 or s.stockCode like concat('%', :q, '%')
                 or s.name      like concat('%', :q, '%')
              )
            """
    )
    Page<HoldingResponseDto> searchHoldingsByUser(
            @Param("userId") Long userId,
            @Param("q") String q,
            Pageable pageable
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Holding h where h.userId = :uid and h.stockCode = :code")
    Optional<Holding> findByIdForUpdate(@Param("uid") Long userId, @Param("code") String stockCode);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Holding h where h.userId = :uid")
    int deleteAllByUserId(@Param("uid") Long userId);

    @Query("""
    select new jooyeon.application.stock.dto.response.HoldingResponseDto(
        s.stockCode,
        s.name,
        h.quantity,
        h.avgPrice,
        h.totalPrice,
        s.listDate
    )
    from Holding h
    join h.stock s
    where h.user.userId = :userId
      and s.stockCode   = :stockCode
""")
    Optional<HoldingResponseDto> findHoldingDetailByUserAndStock(
            @Param("userId") Long userId,
            @Param("stockCode") String stockCode
    );
}
