package jooyeon.application.game.repository;

import io.lettuce.core.dynamic.annotation.Param;
import jooyeon.application.game.entity.Turns;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TurnsRepository extends JpaRepository<Turns, Long> {

    @Query("""
        select max(t.turnId)
        from Turns t
        where t.user.id = :userId
    """)
    Long findLatestTurnIdByUserId(@Param("userId") Long userId);
}
