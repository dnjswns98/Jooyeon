package jooyeon.application.account.repository;

import jakarta.persistence.LockModeType;
import jooyeon.application.account.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.userId = :uid")
    Optional<Account> findByIdForUpdate(@Param("uid") Long uid);
}
