package jooyeon.application.game.repository;

import jooyeon.application.game.entity.GameNews;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface GameNewsRepository extends JpaRepository<GameNews, Long> {

    @Query("select distinct gn.groupId from GameNews gn")
    List<Long> findAllDistinctGroupIds();

    /**
     * 특정 그룹 ID에 속하는 모든 뉴스를 조회합니다.
     * @param groupId 뉴스 그룹 ID
     * @return 해당 그룹의 모든 GameNews 엔티티 목록
     */
    List<GameNews> findAllByGroupId(Long groupId);

}
