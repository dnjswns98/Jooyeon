package jooyeon.application.trading.repository;

import jooyeon.application.trading.dto.response.OfferResponseDto;
import jooyeon.application.trading.entity.Offer;
import jooyeon.application.trading.entity.Offer.OfferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OfferRepository extends JpaRepository<Offer, UUID> {

    @Query("""
        select new jooyeon.application.trading.dto.response.OfferResponseDto(
            o.offerId,
            s.stockCode,
            o.type,
            o.status,
            o.quantity,
            o.price,
            o.traded,
            o.notTraded,
            o.createdAt,
            o.updatedAt
        )
        from Offer o
        join o.stock s
        where o.user.userId = :userId
        and s.stockCode = :stockCode
        and o.status = :status
        order by o.createdAt desc
    """)
    List<OfferResponseDto> findOffersByUserAndStockAndStatus(
            @Param("userId") Long userId,
            @Param("stockCode") String stockCode,
            @Param("status") Offer.OfferStatus status
    );

    @Query("""
    select new jooyeon.application.trading.dto.response.OfferResponseDto(
        o.offerId,
        s.stockCode,
        o.type,
        o.status,
        o.quantity,
        o.price,
        o.traded,
        o.notTraded,
        o.createdAt,
        o.updatedAt
    )
    from Offer o
    join o.stock s
    where o.user.userId = :userId
      and s.stockCode = :stockCode
      and o.status in :statuses
    order by o.createdAt desc
""")
    List<OfferResponseDto> findCompletedOrdersByUserAndStock(
            @Param("userId") Long userId,
            @Param("stockCode") String stockCode,
            @Param("statuses") List<OfferStatus> statuses
    );

    @Query("""
        select new jooyeon.application.trading.dto.response.OfferResponseDto(
            o.offerId,
            s.stockCode,
            o.type,
            o.status,
            o.quantity,
            o.price,
            o.traded,
            o.notTraded,
            o.createdAt,
            o.updatedAt
        )
        from Offer o
        join o.stock s
        where o.user.userId = :userId
        order by o.createdAt desc
    """)
    List<OfferResponseDto> findAllOffersByUserOrderByCreatedAtDesc(@Param("userId") Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
           update Offer o
              set o.status = :toStatus
            where o.user.userId = :userId
              and o.status in :fromStatuses
           """)
    int updateStatusByUserId(Long userId, OfferStatus toStatus, Collection<OfferStatus> fromStatuses);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Offer o where o.user.userId = :userId")
    int deleteByUserId(Long userId);
}
