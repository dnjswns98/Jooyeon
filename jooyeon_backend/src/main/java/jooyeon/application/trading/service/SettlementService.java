package jooyeon.application.trading.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jooyeon.application.account.entity.Account;
import jooyeon.application.account.repository.AccountRepository;
import jooyeon.application.notify.sse.SseNotificationService;
import jooyeon.application.stock.entity.Holding;
import jooyeon.application.stock.repository.HoldingRepository;
import jooyeon.application.trading.dto.event.OrderExecutedMessage;
import jooyeon.application.trading.entity.Offer;
import jooyeon.application.trading.entity.Trade;
import jooyeon.application.trading.repository.OfferRepository;
import jooyeon.application.trading.repository.TradeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SettlementService {

    private final OfferRepository offerRepository;
    private final TradeRepository tradeRepository;
    private final HoldingRepository holdingRepository;
    private final AccountRepository accountRepository;
    private final SseNotificationService sse;

    @PersistenceContext
    private EntityManager em;

    /**
     * 동시성 안전을 위해:
     * 1) Offer → Account → Holding 순으로 비관락
     * 2) Holding 업서트는 유니크 제약 기반 경합 처리
     * 3) @Version 기반 낙관락 충돌 시 짧게 재시도
     * 4) **SSE는 커밋 이후(afterCommit) 발송**
     */
    @Transactional
    public void applyExecution(OrderExecutedMessage msg) {
        doApplyWithRetry(msg, 2); // 낙관락 충돌 시 최대 2회 재시도
    }

    private void doApplyWithRetry(OrderExecutedMessage msg, int retry) {
        try {
            applyOnce(msg);
        } catch (ObjectOptimisticLockingFailureException e) {
            if (retry > 0) {
                doApplyWithRetry(msg, retry - 1);
            } else {
                throw e;
            }
        }
    }

    private void applyOnce(OrderExecutedMessage msg) {
        UUID tradeId = msg.tradeId();
        if (tradeId == null) throw new IllegalArgumentException("tradeId must be provided");

        // 멱등: 이미 처리됨
        if (tradeRepository.existsById(tradeId)) return;

        // 1) Offer 비관락
        Offer offer = em.find(Offer.class, msg.offerId(), LockModeType.PESSIMISTIC_WRITE);
        if (offer == null) throw new IllegalArgumentException("Offer not found: " + msg.offerId());
        if (offer.getStatus() == Offer.OfferStatus.CANCELED || offer.getStatus() == Offer.OfferStatus.FILLED) return;

        int  execQty   = msg.quantity();
        long execPrice = msg.price();
        if (execQty <= 0) throw new IllegalArgumentException("executedQty <= 0");
        if (offer.getTraded() + execQty > offer.getQuantity()) {
            throw new IllegalArgumentException("executedQty exceeds remaining");
        }

        Long   userId    = offer.getUser().getUserId();
        String stockCode = offer.getStock().getStockCode();

        // 2) Account 비관락
        Account account = accountRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("Account not found: " + userId));

        // 3) Holding 업서트 (비관락 조회 → 없으면 insert → 중복키 예외 시 재조회)
        Holding holding = holdingRepository.findByIdForUpdate(userId, stockCode)
                .orElseGet(() -> {
                    Holding created = Holding.builder()
                            .userId(userId)
                            .stockCode(stockCode)
                            .quantity(0)
                            .reservedQuantity(0)
                            .totalPrice(0L)
                            .avgPrice(0L)
                            .build();
                    try {
                        // 경합 시 중복키 예외 가능 — 아래서 재조회
                        holdingRepository.saveAndFlush(created);
                    } catch (DataIntegrityViolationException dup) {
                        // 동시 insert 경합 → 무시하고 아래에서 재조회
                    }
                    return holdingRepository.findByIdForUpdate(userId, stockCode)
                            .orElseThrow(() -> new IllegalStateException("Holding upsert failed"));
                });

        // 금액 계산 (limit 기준 예약, 실제 체결가 적용)
        long reservedUse = Math.multiplyExact(execQty, offer.getPrice()); // 호가 기준 예약 총액
        long actualCost  = Math.multiplyExact(execQty, execPrice);       // 실제 체결 총액

        if (offer.isBuy()) {
            // 예약현금 소진(실체결금액만큼) + 차액 환급
            account.useReservedCash(actualCost);
            long diff = reservedUse - actualCost;
            if (diff > 0) account.releaseCash(diff);
            holding.addBuy(execQty, execPrice);
        } else {
            // 매도: 예약/보유 수량 감소 + 매각대금 입금
            holding.applySellFill(execQty);
            account.deposit(actualCost);

            // 보유량/매수 예약량이 모두 0이면 보유종목 삭제
            if (holding.getQuantity() <= 0 && holding.getReservedQuantity() <= 0) {
                holdingRepository.delete(holding);
            }
        }

        // 주문 누적/상태 갱신
        offer.applyExecution(execQty);

        // 체결 이력 저장(부분 체결도 1건씩 기록) — 멱등
        Trade trade = Trade.builder()
                .tradeId(tradeId)
                .offer(offer)
                .quantity(execQty)
                .price(execPrice)
                .build();
        try {
            tradeRepository.save(trade);
        } catch (DataIntegrityViolationException e) {
            // 동시 저장 경합 → 이미 누가 저장했음 → 멱등 처리
            // 커밋 후 SSE는 그대로 진행(사용자 입장에선 체결됐음을 알리는 게 중요)
        }

        // JPA 더티체킹으로 flush/commit될 것 — 명시 save는 생략 가능
        // holdingRepository.save(holding);
        // accountRepository.save(account);
        // offerRepository.save(offer);

        // 커밋 이후에만 SSE 발송 (부분체결 다발 상황에서도 유실/순서 꼬임 방지)
        publishAfterCommit(
                offer.getUser().getUserId(),
                offer.getOfferId(),
                offer.getType(),
                offer.getStock().getName(),
                offer.getQuantity(),
                offer.getStatus()
        );
    }

    /** 커밋 후(성공 확정) SSE 발송 */
    private void publishAfterCommit(
            Long userId,
            UUID offerId,
            Offer.OfferType type,
            String stockName,
            int quantity,
            Offer.OfferStatus status
    ) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    sse.sendOfferStatus(userId, offerId, type, stockName, quantity, "ORDER_STATUS", status);
                }
            });
        } else {
            // 혹시 트랜잭션 외부에서 호출되면 즉시 발송
            sse.sendOfferStatus(userId, offerId, type, stockName, quantity, "ORDER_STATUS", status);
        }
    }
}
