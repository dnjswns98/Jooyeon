package jooyeon.config.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import jooyeon.application.auth.repository.AuthRepository.LoginProjection;

import java.util.Collection;
import java.util.Collections;

@Getter
public class CustomUserDetails implements UserDetails {

    private final Long userId;
    private final String email;
    private final String password;
    private final String nickname;

    public CustomUserDetails(Long userId, String email, String password, String nickname) {
        this.userId = userId;
        this.email = email;
        this.password = password;
        this.nickname = nickname;
    }

    public static CustomUserDetails fromLoginProjection(LoginProjection p) {
        return new CustomUserDetails(p.getUserId(), p.getEmail(), p.getPassword(), p.getNickname());
    }

    public static CustomUserDetails fromJwtClaims(Long userId, String email, String nickname) {
        return new CustomUserDetails(userId, email, "", nickname); // password 빈 문자열
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // ROLE 접두사 붙이기 (Spring Security 표준)
        return Collections.singleton(() -> "ROLE_USER");
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

}
