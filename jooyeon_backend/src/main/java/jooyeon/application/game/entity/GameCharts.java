package jooyeon.application.game.entity;

import jakarta.persistence.*;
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
    @JoinColumn(name = "stock_code", nullable = false)
    private GameStocks stock;

    @Column(name = "`open`", nullable = false)   // 예약어 충돌 방지
    private Long open;

    @Column(name = "`close`", nullable = false)
    private Long close;

    @Column(name = "`high`", nullable = false)
    private Long high;

    @Column(name = "`low`", nullable = false)
    private Long low;

    @PrePersist
    @PreUpdate
    private void validateOhlc() {
        if (low > open || low > close || low > high) {
            throw new IllegalStateException("최저가는 open/close/high 보다 작거나 같아야합니다.");
        }
        if (high < open || high < close || high < low) {
            throw new IllegalStateException("최고가는 open/clost/low 보다 크거나 같아야합니다.");
        }
    }
}
