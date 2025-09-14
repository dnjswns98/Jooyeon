package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameNews;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface GameNewsRepository extends JpaRepository<GameNews, Long> {

    @Query("select distinct gn.groupId from GameNews gn")
    List<Long> findAllDistinctGroupIds();
}
