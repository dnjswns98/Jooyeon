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

    @Column(name = "title", nullable = false)
    private String title;

    @Lob
    @Column(name = "content", length = 500)
    private String content;

    @Column(name = "review", length = 255)
    private String review;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    @Column(name = "price", nullable = false)
    private Integer price;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    public enum Status {
        POSITIVE, NEUTRAL, NEGATIVE
    }

    @Builder
    public GameNews(String title, String content, String review, Status status){
        this.title = title;
        this.content = content;
        this.review = review;
        this.status = status;
    }
}
