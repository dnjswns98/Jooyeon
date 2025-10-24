package jooyeon.application.trading.service;

import jooyeon.application.account.repository.AccountRepository;
import jooyeon.application.stock.entity.Holding;
import jooyeon.application.stock.repository.HoldingRepository;
import jooyeon.application.stock.repository.StockRepository;
import jooyeon.application.trading.dto.request.OfferRequestDto;
import jooyeon.application.trading.dto.response.OfferResponseDto;
import jooyeon.application.trading.dto.response.TradeResponseDto;
import jooyeon.application.trading.entity.IsMarket;
import jooyeon.application.trading.entity.Offer;
import jooyeon.application.trading.entity.Offer.OfferType;
import jooyeon.application.trading.entity.Offer.OfferStatus;
import jooyeon.application.trading.repository.IsMarketRepository;
import jooyeon.application.trading.repository.OfferRepository;
import jooyeon.application.trading.repository.TradeRepository;
import jooyeon.application.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TradingService {

    private final OfferRepository offerRepository;
    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final TradeRepository tradeRepository;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final IsMarketRepository isMarketRepository;

    @Transactional
    public void placeBuy(Long userId, OfferRequestDto req) {
        var stock = stockRepository.findById(req.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 종목"));
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자"));
        var account = accountRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 계좌"));

        Long totalPrice = req.price() * req.quantity();

        account.reserveCash(totalPrice);

        Offer offer = Offer.builder()
                .user(user)
                .stock(stock)
                .type(OfferType.BUY)
                .status(OfferStatus.OPEN)
                .quantity(req.quantity())
                .price(req.price())
                .traded(0)
                .notTraded(req.quantity())
                .build();

        offerRepository.save(offer);

        IsMarket im = IsMarket.builder()
                .offer(offer)
                .isMarket(req.isMarket())
                .build();
        isMarketRepository.save(im);
    }

    @Transactional
    public void placeSell(Long userId, OfferRequestDto req) {
        var stock = stockRepository.findById(req.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 종목"));
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자"));

        Holding holding = holdingRepository.findByUser_UserIdAndStock_StockCode(userId, req.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("보유하지 않은 종목"));

        holding.reserve(req.quantity());

        Offer offer = Offer.builder()
                .user(user)
                .stock(stock)
                .type(OfferType.SELL)
                .status(OfferStatus.OPEN)
                .quantity(req.quantity())
                .price(req.price())
                .traded(0)
                .notTraded(req.quantity())
                .build();

        offerRepository.save(offer);

        IsMarket im = IsMarket.builder()
                .offer(offer)
                .isMarket(req.isMarket())
                .build();
        isMarketRepository.save(im);
    }

    @Transactional
    public void cancelOrder(Long userId, UUID offerId) {
        Offer offer = offerRepository.findForUpdate(offerId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 주문입니다."));

        if (!offer.getUser().getUserId().equals(userId)) {
            throw new SecurityException("본인 주문만 취소할 수 있습니다.");
        }

        int notTraded = offer.getNotTraded();

        if (notTraded > 0) {
            if (offer.isBuy()) {
                var account = accountRepository.findByIdForUpdate(userId)
                        .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 계좌"));
                long refund = offer.getPrice() * notTraded;
                account.releaseCash(refund); // 예약 현금 환불
            } else { // SELL
                var holding = holdingRepository.findByIdForUpdate(userId, offer.getStock().getStockCode())
                        .orElseThrow(() -> new IllegalArgumentException("보유하지 않은 종목"));
                holding.releaseReserved(notTraded); // 예약 주식 해제
            }
        }

        offer.cancel();
    }

    public List<OfferResponseDto> getOpenOffersByStock(Long userId, String stockCode) {
        List<OfferStatus> statuses = List.of(
                OfferStatus.OPEN,
                OfferStatus.PARTIAL
        );

        return getOffersByStockStatus(userId, stockCode, statuses);
    }

    public List<OfferResponseDto> getCompletedOffersByStock(Long userId, String stockCode) {
        List<OfferStatus> statuses = List.of(
                OfferStatus.FILLED,
                OfferStatus.CANCELED
        );

        return getOffersByStockStatus(userId, stockCode, statuses);
    }

    @Transactional(readOnly = true)
    public List<OfferResponseDto> getOffersByStockStatus(
            Long userId,
            String stockCode,
            List<OfferStatus> statuses
    ) {
        return offerRepository.findOffersByUserAndStockStatuses(
                userId, stockCode, statuses
        );
    }

    @Transactional(readOnly = true)
    public Page<OfferResponseDto> getAllOffers(Long userId, Pageable pageable) {
        return offerRepository.findAllOffersByUser(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<TradeResponseDto> getTradeHistory(Long userId, Pageable pageable) {
        return tradeRepository.findTradesByUserId(userId, pageable);
    }
}
