package jooyeon.application.auth.service;

import jooyeon.application.auth.dto.login.LoginRequestDto;
import jooyeon.application.auth.dto.login.LoginResponseDto;
import jooyeon.application.auth.dto.token.AccessTokenResponseDto;
import jooyeon.application.auth.dto.token.RefreshRequestDto;
import jooyeon.application.auth.repository.AuthRepository;
import jooyeon.application.auth.repository.AuthRepository.ReissueProjection;
import jooyeon.common.jwt.JwtProvider;
import jooyeon.common.jwt.JwtUserDto;
import jooyeon.config.security.CustomUserDetails;
import jooyeon.config.security.CustomUserDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final CustomUserDetailsService userDetailsService;
    private final JwtProvider jwtProvider;
    private final AuthRepository authRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public LoginResponseDto login(LoginRequestDto request) {
        CustomUserDetails user = loadUserDetails(request.getEmail());
        verifyPassword(request.getPassword(), user.getPassword());

        JwtUserDto jwtUser = createJwtUser(user.getUserId(), user.getEmail(),  user.getNickname());
        String accessToken = jwtProvider.generateToken(jwtUser);
        String refreshToken = jwtProvider.generateRefreshToken(jwtUser);

        updateRefreshToken(user, refreshToken);

        return new LoginResponseDto(accessToken, refreshToken);
    }

    @Transactional(readOnly = true)
    public AccessTokenResponseDto reissue(RefreshRequestDto request) {
        String refreshToken = request.getRefreshToken();
        validateRefreshToken(refreshToken);

        String email = jwtProvider.getEmailFromToken(refreshToken);
        ReissueProjection user = findReissueUser(email);
        verifyStoredRefreshToken(refreshToken, user.getRefreshToken());

        String newAccessToken = jwtProvider.generateToken(
                createJwtUser(user.getUserId(), user.getEmail(), user.getNickname())
        );

        return new AccessTokenResponseDto(newAccessToken);
    }

    @Transactional
    public void logout(String email) {
        int updated = authRepository.clearRefreshTokenByEmail(email);
        assertUpdatedCount(updated);
    }

    private CustomUserDetails loadUserDetails(String email) {
        return (CustomUserDetails) userDetailsService.loadUserByUsername(email);
    }

    private void verifyPassword(String rawPassword, String encodedPassword) {
        if (!passwordEncoder.matches(rawPassword, encodedPassword)) {
            throw new IllegalArgumentException("비밀번호가 일치하지 않습니다.");
        }
    }

    private void verifyStoredRefreshToken(String requestToken, String storedToken) {
        if (!requestToken.equals(storedToken)) {
            throw new IllegalArgumentException("DB에 저장된 Refresh Token과 일치하지 않음");
        }
    }

    private void validateRefreshToken(String refreshToken) {
        if (!jwtProvider.validateToken(refreshToken)) {
            throw new IllegalArgumentException("유효하지 않은 Refresh Token");
        }
    }

    private void updateRefreshToken(CustomUserDetails user, String refreshToken) {
        authRepository.updateRefreshToken(user.getUserId(), refreshToken);
    }

    private ReissueProjection findReissueUser(String email) {
        return authRepository.findReissueByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다"));
    }

    private JwtUserDto createJwtUser(Long userId, String email, String nickname) {
        return new JwtUserDto(userId, email, nickname);
    }

    private static void assertUpdatedCount(int updated) {
        if (updated == 0) {
            throw new IllegalArgumentException("사용자를 찾을 수 없습니다.");
        }
    }
}
