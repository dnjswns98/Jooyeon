package jooyeon.application.game.repository;

import jooyeon.application.game.entity.Turns;
import jooyeon.application.user.entity.Users;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TurnsRepository extends JpaRepository<Turns, Long> {

    @Query("""
        select max(t.turnDate)
        from Turns t
        where t.user.id = :userId
    """)
    LocalDate findLatestTurnDateByUserId(@Param("userId") Long userId);

    boolean existsByUserAndTurnDate(Users user, LocalDate turnDate);

    List<Turns> findByUserAndTurnDateBetweenOrderByTurnDateAsc(Users user, LocalDate start, LocalDate end);

    @Query("""
        select t.groupId
        from Turns t
        where t.user = :user
    """)
    List<Long> findUsedGroupIdByUser(@Param("user") Users user);

    @Modifying
    @Query("delete from Turns t where t.user = :user")
    void deleteAllByUser(@Param("user") Users user);

    @Modifying
    @Query("""
        delete 
        from Turns t 
        where t.user = :user 
        and t.turnDate = :date
    """)
    void deleteByUserAndDate(@Param("user") Users user, @Param("date") LocalDate date);
}
