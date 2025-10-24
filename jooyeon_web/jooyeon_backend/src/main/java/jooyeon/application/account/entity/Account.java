package jooyeon.application.account.entity;

import jakarta.persistence.*;
import jooyeon.application.user.entity.Users;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Account {

    @Id
    @Column(name = "user_id")
    private Long userId;   // users.user_id와 1:1

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private Users user;

    /** 가용 현금 */
    @Column(nullable = false)
    private Long balance;

    /** 주문으로 묶여있는 현금(매수 예약분) */
    @Column(nullable = false)
    private Long reservedBalance;

    @Column(nullable = false)
    private Long resetCount;

    @Column(nullable = false)
    private LocalDateTime resetedAt;

    public void reserveCash(long amount) {
        if (balance < amount) {
            throw new IllegalArgumentException("현금 부족");
        }
        balance -= amount;
        reservedBalance += amount;
    }

    public void releaseCash(long amount) {
        if (amount < 0) throw new IllegalArgumentException("amount < 0");
        reservedBalance -= amount;
        balance += amount;
    }

    public void useReservedCash(long amount) {
        if (reservedBalance < amount) {
            throw new IllegalArgumentException("예약 현금 부족");
        }
        reservedBalance -= amount;
    }

    // 매도 대금 등 순입금
    public void deposit(long amount) {
        if (amount < 0) throw new IllegalArgumentException("amount < 0");
        balance += amount;
    }

    public void reset(long initialBalance) {
        this.balance = initialBalance;
        this.reservedBalance = 0L;
        this.resetCount = this.resetCount + 1;
        this.resetedAt = LocalDateTime.now();
    }
}
