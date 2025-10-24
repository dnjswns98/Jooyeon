package jooyeon.application.user.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class RegistResponseDto {
    private Long userId;
    private String email;
    private String nickname;
}
