package jooyeon.application.game.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "game_news")
@Getter
@NoArgsConstructor
public class GameNews {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "news_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private GameNewsGroup group;

    @Column(name = "title", nullable = false)
    private String title;

    @Lob
    @Column(name = "content")
    private String content;

    @Column(name = "review", length = 255)
    private String review;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    public enum Status {
        POSITIVE, NEGATIVE
    }

    @Builder
    public GameNews(String title, String content, String review, Status status){
        this.title = title;
        this.content = content;
        this.review = review;
        this.status = status;
    }
}
