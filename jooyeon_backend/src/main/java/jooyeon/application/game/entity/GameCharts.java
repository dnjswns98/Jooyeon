package jooyeon.application.game.entity;

import jakarta.persistence.*;
import jooyeon.application.game.entity.id.GameChartsId;
import lombok.*;

@Entity
@Table(name = "game_charts")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GameCharts {

    @EmbeddedId
    private GameChartsId id;

    @MapsId("turnId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private Turns turn;

    @MapsId("stockCode")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_code", referencedColumnName = "stock_code", nullable = false)
    private GameStocks stock;

    @Column(name = "open", nullable = false)   // 예약어 충돌 방지
    private Long open;

    @Column(name = "close", nullable = false)
    private Long close;

    @Column(name = "high", nullable = false)
    private Long high;

    @Column(name = "low", nullable = false)
    private Long low;

    public static GameCharts of(Turns turn, GameStocks stock,
                                Long open, Long close, Long high, Long low) {
        GameCharts gc = new GameCharts();
        gc.turn  = turn;
        gc.stock = stock;
        gc.id    = new GameChartsId(turn.getTurnId(), stock.getStockCode());
        gc.open  = open;
        gc.close = close;
        gc.high  = high;
        gc.low   = low;
        return gc;
    }

    @PrePersist
    @PreUpdate
    private void validateOhlc() {
        if (low > open || low > close || low > high) {
            throw new IllegalStateException("최저가는 open/close/high 보다 작거나 같아야합니다.");
        }
        if (high < open || high < close || high < low) {
            throw new IllegalStateException("최고가는 open/close/low 보다 크거나 같아야합니다.");
        }
    }
}
