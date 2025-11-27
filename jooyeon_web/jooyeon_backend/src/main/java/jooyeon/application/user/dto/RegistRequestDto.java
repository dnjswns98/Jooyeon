package jooyeon.application.user.dto;

import lombok.Getter;

@Getter
public class RegistRequestDto {
    private String email;
    private String nickname;
    private String password;
}
