package jooyeon.application.game.entity;

import jakarta.persistence.*;
import jooyeon.application.user.entity.Users;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "turns")
@Getter
@NoArgsConstructor
public class Turns {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "turn_id")
    private Long turnId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="user_id", nullable=false)
    private Users user;

    @Column(name = "turn_date", nullable = false)
    private LocalDate turnDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "buy_news")
    private GameNews buyNews;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    @Builder
    private Turns(Users user, LocalDate turnDate, GameNews buyNews, Long groupId) {
        this.user = user;
        this.turnDate = turnDate;
        this.buyNews = buyNews;
        this.groupId = groupId;
    }

    public void setBuyNews(GameNews buyNews) {
        this.buyNews = buyNews;
    }
}
