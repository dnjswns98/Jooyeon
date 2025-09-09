package jooyeon.application.game.repository;

import jooyeon.application.game.entity.Games;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface GameRepository extends JpaRepository<Games, Long> {
    Optional<Games> findByUserId(Long userId);
}