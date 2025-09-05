package jooyeon.application.game.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "game_stocks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GameStocks {
    @Id
    @Column(name = "stock_code", length = 6, nullable = false)
    private String stockCode;

    @Column(name = "name", length = 100, nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "sector", length = 50, nullable = false)
    private String sector;

    public enum Sector {
        ENERGY,                 // 에너지
        MATERIALS,              // 소재
        INDUSTRIALS,            // 산업재
        CONSUMER_DISCRETIONARY, // 경기소비재
        CONSUMER_STAPLES,       // 필수소비재
        HEALTH_CARE,            // 헬스케어
        FINANCIALS,             // 금융
        INFORMATION_TECHNOLOGY, // 정보기술
        COMMUNICATION_SERVICES, // 커뮤니케이션 서비스
        UTILITIES,              // 유틸리티
        REAL_ESTATE             // 부동산
    }
}
