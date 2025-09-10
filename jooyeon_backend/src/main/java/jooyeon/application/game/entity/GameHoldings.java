package jooyeon.application.game.entity;

import jakarta.persistence.*;
import jooyeon.application.game.entity.id.GameHoldingsId;
import jooyeon.application.user.entity.Users;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "game_holdings")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GameHoldings {

    @EmbeddedId
    private GameHoldingsId id;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="user_id", nullable=false)
    private Users user;

    @MapsId("stockCode")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_code", nullable = false)
    private GameStocks stock;

    @Column(name = "quantity", nullable = false)
    private Long quantity;

    @Column(name = "total_price", nullable = false)
    private Long totalPrice;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "avg_price", nullable = false)
    private Long avgPrice;

    @Builder
    private GameHoldings(Users user, GameStocks stock, Long quantity, Long totalPrice) {
        this.id = new GameHoldingsId(user.getUserId(), stock.getStockCode());
        this.user = user;
        this.stock = stock;
        this.quantity = quantity;
        this.totalPrice = totalPrice;
        this.avgPrice = totalPrice / quantity;
    }

    public void buy(Long qty, long pricePerShare) {
        if (qty <= 0) throw new IllegalArgumentException("qty must be > 0");
        if (pricePerShare < 0) throw new IllegalArgumentException("price must be >= 0");
        this.quantity += qty;
        this.totalPrice += pricePerShare * qty;
        this.avgPrice = this.totalPrice / this.quantity;
    }

    public long sell(long qty, long sellPricePerShare) {
        if (qty <= 0) throw new IllegalArgumentException("qty must be > 0");
        if (sellPricePerShare < 0) throw new IllegalArgumentException("sellPricePerShare must be >= 0");
        if (quantity < qty) throw new IllegalStateException("insufficient quantity");

        // 매도 손익 = (실제 매도가 - 평단가) × 매도 수량
        long profitLoss = (sellPricePerShare - this.avgPrice) * qty;

        // 매도 후 남은 수량
        this.quantity -= qty;

        // 남은 총 원가 재계산 (평단가 * 남은 수량)
        this.totalPrice = (this.quantity == 0) ? 0L : this.avgPrice * this.quantity;

        if (this.quantity == 0) {
            this.avgPrice = 0L;
        }

        return profitLoss;
    }
}
