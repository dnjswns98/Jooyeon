package jooyeon.application.game.entity;

import jakarta.persistence.*;
import jooyeon.application.user.entity.Users;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "games")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Games {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private Users user;

    @Column(name = "now_date", nullable = false)
    private LocalDate nowDate;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "finished_at")
    private LocalDate finishedAt;

    @Column(name = "withholding", nullable = false)
    private Long withholding = 0L;

    @Builder
    public Games(Users user, LocalDate startDate, Long withholding, int days) {
        this.user = user;
        this.nowDate = startDate;
        this.withholding = withholding;
        this.finishedAt = startDate.plusDays(days);
    }

    @PrePersist
    void syncPk() {
        if (this.userId == null && this.user != null) {
            this.userId = this.user.getUserId();  // persist 직전 PK 동기화
        }
    }

    public void nextDay() {
        this.nowDate = this.nowDate.plusDays(1);
    }

    public boolean isFinished() {
        return !nowDate.isBefore(finishedAt);
    }

    public void updateWithholding(Long amount) {
        this.withholding = amount;
    }

    public LocalDate extendByDays(int days) {
        if (days <= 0) throw new IllegalArgumentException("연장 일수는 양수여야 합니다.");
        this.finishedAt = this.finishedAt.plusDays(days);
        return this.finishedAt;
    }
}
