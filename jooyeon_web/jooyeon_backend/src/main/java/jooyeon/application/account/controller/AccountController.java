package jooyeon.application.account.controller;

import jooyeon.application.account.dto.AccountResponseDto;
import jooyeon.application.account.service.AccountService;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/account")
public class AccountController {

    private final AccountService accountService;
    @GetMapping("/")
    public ResponseEntity<AccountResponseDto> getAccountInfo(@AuthenticationPrincipal CustomUserDetails user) {
        if (user == null) return ResponseEntity.status(401).build();
        return accountService.getAccount(user.getUserId())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
    @PostMapping("/reset")
    public ResponseEntity<Map<String, String>> reset(@AuthenticationPrincipal CustomUserDetails user) {
        if (user == null) return ResponseEntity.status(401).build();
        accountService.resetForUser(user.getUserId());
        return ResponseEntity.ok(Map.of("message", "success"));
    }
}
