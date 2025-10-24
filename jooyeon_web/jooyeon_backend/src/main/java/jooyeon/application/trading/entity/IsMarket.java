package jooyeon.application.trading.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "is_market")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class IsMarket {
    @Id
    @Column(name = "offer_id", nullable = false, columnDefinition = "BINARY(16)")
    private UUID offerId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "offer_id")
    private Offer offer;

    @Column(name = "is_market", nullable = false)
    private Boolean isMarket;
}

