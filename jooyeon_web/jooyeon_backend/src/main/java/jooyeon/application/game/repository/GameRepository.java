package jooyeon.application.game.repository;

import jooyeon.application.game.entity.Games;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface GameRepository extends JpaRepository<Games, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Games> findByUserId(Long userId);
}