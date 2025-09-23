package jooyeon.application.stock.entity;

import jakarta.persistence.*;
import jooyeon.application.stock.entity.id.HoldingId;
import jooyeon.application.user.entity.Users;

import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "holdings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@IdClass(HoldingId.class)
@EntityListeners(AuditingEntityListener.class)
public class Holding {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Id
    @Column(name = "stock_code", length = 6)
    private String stockCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", insertable = false, updatable = false)
    private Users user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stock_code", insertable = false, updatable = false)
    private Stocks stock;

    @Column(nullable = false)
    private Integer quantity;

    @Builder.Default
    @Column(name = "reserved_quantity", nullable = false)
    private Integer reservedQuantity = 0;

    @Column(nullable = false)
    private Long totalPrice;

    @Column(nullable = false)
    private Long avgPrice;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    // 현재 매도 가능 수량
    public long availableToSell() {
        return quantity - reservedQuantity;
    }

    // 매도 주문 시 예약만 증가 (보유 수량은 그대로)
    public void reserve(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("수량 오류");
        if (availableToSell() < qty) throw new IllegalArgumentException("매도 가능 수량 부족");
        this.reservedQuantity += qty;
    }

    // 매수 체결 반영: 수량/총매입가/평단 갱신
    public void addBuy(int qty, long price) {
        if (qty <= 0) throw new IllegalArgumentException("qty <= 0");
        long amount = Math.multiplyExact(qty, price);
        long newTotal = this.totalPrice + amount;
        int newQty = this.quantity + qty;

        this.quantity = newQty;
        this.totalPrice = newTotal;
        this.avgPrice = (newQty == 0) ? 0L : newTotal / newQty;
    }

    // 매도 체결 반영: 예약수량 및 보유수량 감소(평단 유지)
    public void applySellFill(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("qty <= 0");
        if (this.reservedQuantity < qty) throw new IllegalStateException("예약수량 부족");
        if (this.quantity < qty) throw new IllegalStateException("보유수량 부족");

        this.reservedQuantity -= qty;
        this.quantity -= qty;

        this.totalPrice = (this.quantity == 0) ? 0L : this.avgPrice * this.quantity;
    }

    // 매도 주문 취소
    public void releaseReserved(int qty) {
        if (qty <= 0) return; // 0이면 무시
        if (this.reservedQuantity < qty) {
            throw new IllegalStateException("취소할 예약 수량이 부족합니다.");
        }
        this.reservedQuantity -= qty;
    }
}
