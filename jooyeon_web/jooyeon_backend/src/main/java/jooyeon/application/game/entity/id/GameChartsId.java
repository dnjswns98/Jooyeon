package jooyeon.application.game.entity.id;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.io.Serializable;

@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class GameChartsId implements Serializable {

    @Column(name = "turn_id", nullable = false)
    private Long turnId;

    @Column(name = "stock_code", length = 6, nullable = false)
    private String stockCode;
}
