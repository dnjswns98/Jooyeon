package jooyeon.application.game.controller;

import jooyeon.application.game.dto.response.StockListResponseDto;
import jooyeon.application.game.service.GameService;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/game")
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;

    @GetMapping("/stocks")
    public ResponseEntity<List<StockListResponseDto>> getStocks(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(gameService.getStocksAtUserLatestTurn(user.getUserId()));
    }
}
