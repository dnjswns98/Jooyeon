package jooyeon.application.trading.service;

import jooyeon.application.stock.entity.Holding;
import jooyeon.application.stock.repository.HoldingRepository;
import jooyeon.application.stock.repository.StockRepository;
import jooyeon.application.trading.dto.request.OfferRequestDto;
import jooyeon.application.trading.entity.Offer;
import jooyeon.application.trading.entity.Offer.OfferType;
import jooyeon.application.trading.entity.Offer.OfferStatus;
import jooyeon.application.trading.repository.OfferRepository;
import jooyeon.application.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class TradingService {

    private final OfferRepository offerRepository;
    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final UserRepository userRepository;

    public void placeBuy(Long userId, OfferRequestDto req) {
        var stock = stockRepository.findById(req.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 종목"));
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자"));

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
    }

    public void placeSell(Long userId, OfferRequestDto req) {
        var stock = stockRepository.findById(req.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 종목"));
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 사용자"));

        Holding holding = holdingRepository.findByUser_UserIdAndStock_StockCode(userId, req.stockCode())
                .orElseThrow(() -> new IllegalArgumentException("보유하지 않은 종목"));

        if (holding.getQuantity() < req.quantity()) {
            throw new IllegalArgumentException("보유 수량 부족");
        }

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
    }
}
