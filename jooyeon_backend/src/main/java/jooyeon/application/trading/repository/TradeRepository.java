package jooyeon.application.trading.repository;

import jooyeon.application.trading.dto.response.TradeResponseDto;
import jooyeon.application.trading.entity.Trade;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TradeRepository extends JpaRepository<Trade, UUID> {

    @Query("""
        select new jooyeon.application.trading.dto.response.TradeResponseDto(
            t.tradeId,
            o.offerId,
            o.type,
            s.name,
            s.stockCode,
            t.quantity,
            t.price,
            t.createdAt
        )
        from Trade t
        join t.offer o
        join o.stock s
        where o.user.userId = :userId
    """)
    Page<TradeResponseDto> findTradesByUserId(@Param("userId") Long userId, Pageable pageable);


    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
           delete from Trade t
           where t.offer.offerId in (
                 select o.offerId from Offer o where o.user.userId = :userId
           )
           """)
    int deleteByUserId(Long userId);
}
