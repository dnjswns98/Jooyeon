package jooyeon.application.game.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "game_stocks_starter")
@Getter
@NoArgsConstructor
public class GameStocksStarter {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_code", nullable = false)
    private GameStocks stock;

    @Column(name = "turn", nullable = false)
    private Long turn;

    @Column(name = "`open`", nullable = false)
    private Long open;

    @Column(name = "`close`", nullable = false)
    private Long close;

    @Column(name = "`high`", nullable = false)
    private Long high;

    @Column(name = "`low`", nullable = false)
    private Long low;

    @Builder
    public GameStocksStarter(GameStocks stock, Long turn,
                             Long open, Long close,
                             Long high, Long low) {
        this.stock = stock;
        this.turn = turn;
        this.open = open;
        this.close = close;
        this.high = high;
        this.low = low;
    }
}

