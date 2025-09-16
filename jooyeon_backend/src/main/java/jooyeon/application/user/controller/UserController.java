package jooyeon.application.user.controller;

import jooyeon.application.game.service.GameService;
import jooyeon.application.user.dto.RegistRequestDto;
import jooyeon.application.user.dto.RegistResponseDto;
import jooyeon.application.user.service.UserService;
import jooyeon.common.jwt.JwtProvider;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/user")
public class UserController {

    private final UserService userService;
    private final GameService gameService;

    @PostMapping("/regist")
    public ResponseEntity<RegistResponseDto> registerAmbulance(@RequestBody RegistRequestDto request) {
        RegistResponseDto response = userService.regist(request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/")
    public ResponseEntity<Void> deleteUser(@AuthenticationPrincipal CustomUserDetails user) {
        if (user == null) {
            return ResponseEntity.status(401).build();
        }
        gameService.deleteGame(user.getUserId());
        userService.deleteUser(user.getUserId());
        return ResponseEntity.ok().build();
    }
}
