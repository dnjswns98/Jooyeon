package jooyeon.application.stock.entity.id;

import jakarta.persistence.Column;
import lombok.*;

import java.io.Serializable;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class HoldingId implements Serializable {
    private Long userId;
    private String stockCode;
}
