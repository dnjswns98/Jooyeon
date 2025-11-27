package jooyeon.application.auth.dto.token;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class AccessTokenResponseDto {
    private final String accessToken;
}
