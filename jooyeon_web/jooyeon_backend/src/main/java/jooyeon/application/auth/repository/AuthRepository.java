package jooyeon.application.auth.repository;

import jooyeon.application.user.entity.Users;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AuthRepository extends JpaRepository<Users, Long> {

    @Query("""
       select u.userId as userId,
              u.email as email,
              u.password as password,
              u.nickname as nickname
       from Users u
       where u.email = :email
       """)
    Optional<LoginProjection> findUserByEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value =
            "update users " +
                    "set refresh_token = :refreshToken " +
                    "where user_id = :userId", nativeQuery = true)
    int updateRefreshToken(@Param("userId") Long userId, @Param("refreshToken") String refreshToken);

    @Query("""
    select u.userId      as userId,
           u.email       as email,
           u.nickname    as nickname,
           u.refreshToken as refreshToken
    from Users u
    where u.email = :email
    """)
    Optional<ReissueProjection> findReissueByEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value =
            "update users " +
                    "set refresh_token = NULL " +
                    "where email = :email", nativeQuery = true)
    int clearRefreshTokenByEmail(@Param("email") String email);

    interface LoginProjection {
        Long getUserId();
        String getEmail();
        String getNickname();
        String getPassword();
    }

    interface ReissueProjection {
        Long getUserId();
        String getEmail();
        String getNickname();
        String getRefreshToken();
    }
}
