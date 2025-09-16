package jooyeon.application.trading.entity;

import jakarta.persistence.*;
import jooyeon.application.user.entity.Users;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Account {

    @Id
    @Column(name = "user_id")
    private Long userId;   // users.user_id와 1:1

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private Users user;

    @Column(nullable = false)
    private Long withholding;

    @Column(nullable = false)
    private Long resetCount;

    @Column(nullable = false)
    private LocalDateTime resetedAt;
}
