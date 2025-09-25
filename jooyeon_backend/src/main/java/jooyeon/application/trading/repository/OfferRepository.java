package jooyeon.application.trading.repository;

import jakarta.persistence.LockModeType;
import jooyeon.application.trading.dto.response.OfferResponseDto;
import jooyeon.application.trading.entity.Offer;
import jooyeon.application.trading.entity.Offer.OfferStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OfferRepository extends JpaRepository<Offer, UUID> {

    @Query("""
        select new jooyeon.application.trading.dto.response.OfferResponseDto(
            o.offerId,
            s.stockCode,
            s.name,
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
    List<OfferResponseDto> findOffersByUserAndStockStatuses(
            @Param("userId") Long userId,
            @Param("stockCode") String stockCode,
            @Param("statuses") List<OfferStatus> statuses
    );

    @Query(value = """
            select new jooyeon.application.trading.dto.response.OfferResponseDto(
                o.offerId,
                s.stockCode,
                s.name,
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
            """,
            countQuery = """
            select count(o)
            from Offer o
            where o.user.userId = :userId
           """)
    Page<OfferResponseDto> findAllOffersByUser(@Param("userId") Long userId, Pageable pageable);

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Offer o where o.offerId = :id")
    Optional<Offer> findForUpdate(@Param("id") UUID id);
}
