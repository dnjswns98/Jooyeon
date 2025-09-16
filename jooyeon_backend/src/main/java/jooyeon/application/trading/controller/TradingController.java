package jooyeon.application.trading.controller;

import jooyeon.application.trading.dto.request.OfferRequestDto;
import jooyeon.application.trading.service.TradingService;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trading")
public class TradingController {

    private final TradingService tradingService;

    @PostMapping("/buy")
    public ResponseEntity<Map<String, String>> buy(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody OfferRequestDto request
    ) {
        tradingService.placeBuy(user.getUserId(), request);
        return ResponseEntity.ok(Map.of("message", "success"));
    }

    @PostMapping("/sell")
    public ResponseEntity<Map<String, String>> sell(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody OfferRequestDto request
    ) {
        tradingService.placeSell(user.getUserId(), request);
        return ResponseEntity.ok(Map.of("message", "success"));
    }
}
