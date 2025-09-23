package jooyeon.application.account.service;

import jooyeon.application.account.dto.AccountResponseDto;
import jooyeon.application.account.entity.Account;
import jooyeon.application.account.repository.AccountRepository;
import jooyeon.application.trading.entity.Offer.OfferStatus;
import jooyeon.application.trading.repository.OfferRepository;
import jooyeon.application.trading.repository.TradeRepository;
import jooyeon.application.user.entity.Users;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final OfferRepository offerRepository;
    private final TradeRepository tradeRepository;

    private static final Long INITIAL_BALANCE = 50_000_000L;

    @Transactional
    public Account createForUser(Users user) {
        Account account = Account.builder()
                .user(user)
                .balance(INITIAL_BALANCE)       // 초기 가용 현금
                .reservedBalance(0L)          // 예약 현금
                .resetCount(0L)
                .resetedAt(LocalDateTime.now())
                .build();

        return accountRepository.save(account);
    }

    @Transactional
    public void deleteForUser(Long userId) {
        // 1) 모든 주문 상태를 CANCELLED 로 변경
        offerRepository.updateStatusByUserId(
                userId,
                OfferStatus.CANCELLED,
                EnumSet.of(OfferStatus.OPEN, OfferStatus.PARTIAL)
        );

        // 2) 체결 내역 삭제
        tradeRepository.deleteByUserId(userId);

        // 3) 주문 삭제
        offerRepository.deleteByUserId(userId);

        // 4) 계좌 삭제
        accountRepository.findById(userId).ifPresent(accountRepository::delete);
    }

    @Transactional
    public void resetForUser(Long userId) {
        // 미체결 주문 상태 CANCELLED
        offerRepository.updateStatusByUserId(
                userId,
                OfferStatus.CANCELLED,
                EnumSet.of(OfferStatus.OPEN, OfferStatus.PARTIAL)
        );

        // 주문,체결 내역 삭제
        tradeRepository.deleteByUserId(userId);
        offerRepository.deleteByUserId(userId);

        Account account = accountRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("계좌 없음"));
        account.reset(INITIAL_BALANCE);
    }

    @Transactional(readOnly = true)
    public Optional<AccountResponseDto> getAccount(Long userId) {
        return accountRepository.findById(userId)
                .map(AccountResponseDto::new);
    }
}
