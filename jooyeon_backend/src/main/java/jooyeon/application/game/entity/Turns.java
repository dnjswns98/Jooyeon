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
    @JoinColumn(name = "news1")
    private GameNews news1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "news2")
    private GameNews news2;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "news3")
    private GameNews news3;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "news4")
    private GameNews news4;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "buy_news")
    private GameNews buyNews;
}
