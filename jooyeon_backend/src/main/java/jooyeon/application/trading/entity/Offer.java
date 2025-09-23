package jooyeon.application.trading.entity;

import jakarta.persistence.*;
import jooyeon.application.stock.entity.Stocks;
import jooyeon.application.user.entity.Users;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "offers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class Offer {

    @Id
    @GeneratedValue
    @Column(name = "offer_id", columnDefinition = "BINARY(16)")
    private UUID offerId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private Users user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_code", nullable = false)
    private Stocks stock;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferStatus status;

    @Column(nullable = false)
    private Integer quantity;

    @Column(nullable = false)
    private Long price;

    @Column(nullable = false)
    private Integer traded;

    @Column(nullable = false)
    private Integer notTraded;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public enum OfferType {
        BUY, SELL
    }

    public enum OfferStatus {
        OPEN, PARTIAL, FILLED, CANCELLED
    }

    public void cancel() {
        if (this.status == OfferStatus.FILLED || this.status == OfferStatus.CANCELLED) {
            throw new IllegalStateException("이미 종료된 주문은 취소할 수 없습니다.");
        }
        this.status = OfferStatus.CANCELLED;
    }

    // 체결 누적 반영: traded/notTraded 갱신 + 상태 전이
    public void applyExecution(int filledQty) {
        if (filledQty <= 0) throw new IllegalArgumentException("filledQty <= 0");
        int newTraded = this.traded + filledQty;
        if (newTraded > this.quantity) throw new IllegalStateException("체결 수량이 잔량을 초과");

        this.traded = newTraded;
        this.notTraded = this.quantity - newTraded;
        this.status = (this.notTraded == 0) ? OfferStatus.FILLED : OfferStatus.PARTIAL;
    }

    public boolean isBuy()  { return this.type == OfferType.BUY; }
    public boolean isSell() { return this.type == OfferType.SELL; }
}

