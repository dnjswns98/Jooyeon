package jooyeon.application.game.entity;

import jakarta.persistence.*;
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
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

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
}
