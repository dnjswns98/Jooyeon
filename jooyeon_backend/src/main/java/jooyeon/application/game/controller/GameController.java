package jooyeon.application.game.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jooyeon.application.game.dto.request.StockRequestDto;
import jooyeon.application.game.dto.response.*;
import jooyeon.application.game.dto.fastapi.DayBarDto;
import jooyeon.application.game.service.GameNewsService;
import jooyeon.application.game.service.GameNextTurnService;
import jooyeon.application.game.service.GameService;
import jooyeon.application.game.service.GameStartService;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;


import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;


import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/game")
@RequiredArgsConstructor
@Tag(name = "Game API", description = "주식 게임 관련 API")
public class GameController {

    private final GameService gameService;
    private final GameStartService gameStartService;
    private final GameNextTurnService gameNextTurnService;
    private final GameNewsService gameNewsService;

    @Operation(summary = "게임 시작", description = "게임 초기 세팅 진행")
    @PostMapping("/start")
    public ResponseEntity<Map<String, List<DayBarDto>>> start(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(gameStartService.start(user.getUserId()));
    }

    @Operation(summary = "다음 턴", description = "다음 턴 진행")
    @PostMapping("/next")
    public ResponseEntity<NextTurnResponseDto> next(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(gameNextTurnService.next(user.getUserId()));
    }

    @Operation(summary = "게임 초기화")
    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@AuthenticationPrincipal CustomUserDetails user) {
        gameService.deleteGame(user.getUserId());
        return ResponseEntity.noContent().build();
    }


    @Operation(summary = "주가 목록 조회", description = "로그인한 유저의 최신 턴에서 모든 종목 정보 조회")
    @GetMapping("/stocks")
    public ResponseEntity<List<StockListResponseDto>> getStocks(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(gameService.getStocksAtUserLatestDate(user.getUserId()));
    }

    @GetMapping("/stocks/search")
    @Operation(summary = "주식 종목 검색", description = "stockCode 또는 종목명(name)으로 검색 ")
    public ResponseEntity<List<StockListResponseDto>> searchStocks(
            @AuthenticationPrincipal CustomUserDetails user,
            @Parameter(description = "키워드(종목코드/이름). 없으면 전체")
            @RequestParam(required = false) String keyword
    ) {
        return ResponseEntity.ok(gameService.searchStocks(user.getUserId(), keyword));
    }

    @Operation(summary = "주식 매수", description = "지정한 종목을 지정한 수량만큼 매수합니다.")
    @PostMapping("/stocks/buy")
    public ResponseEntity<HoldingResponseDto> buyStock(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody StockRequestDto request
    ) {
        return ResponseEntity.ok(gameService.buyStock(user.getUserId(), request));
    }

    @Operation(summary = "주식 매도", description = "지정한 종목을 지정한 수량만큼 매도합니다.")
    @PostMapping("/stocks/sell")
    public ResponseEntity<HoldingResponseDto> sellStock(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody StockRequestDto request
    ) {
        return ResponseEntity.ok(gameService.sellStock(user.getUserId(), request));
    }

    @Operation(summary = "보유 주식 조회", description = "로그인한 유저의 보유 주식 조회")
    @GetMapping("/holdings")
    public ResponseEntity<List<HoldingResponseDto>> getHoldings(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(gameService.getHoldings(user.getUserId()));
    }

    @Operation(summary = "종목 차트 조회 (최신 10일)", description = "지정한 종목의 최신 10일간 OHLC 데이터를 조회합니다.")
    @GetMapping("/charts/{stockCode}")
    public ResponseEntity<List<ChartDataResponseDto>> getChartData(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable String stockCode
    ) {
        return ResponseEntity.ok(gameService.getChartData(user.getUserId(), stockCode));
    }

    @GetMapping("/holdings/search")
    @Operation(summary = "보유 주식 검색", description = "stockCode 또는 종목명(name)으로 보유 주식 검색")
    public ResponseEntity<List<HoldingResponseDto>> search(
            @AuthenticationPrincipal CustomUserDetails user,
            @Parameter(description = "키워드(종목코드/이름). 없으면 전체")
            @RequestParam(required = false) String keyword
    ) {
        return ResponseEntity.ok(gameService.searchHoldings(user.getUserId(), keyword));
    }

    @Operation(summary = "포트폴리오 요약 조회", description = "수익률, 평가손익, 잔고평가, 주문가능, 추정자산 반환")
    @GetMapping("/summary")
    public ResponseEntity<PortfolioSummaryResponseDto> summary(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(gameService.getSummary(user.getUserId()));
    }

    @Operation(summary = "게임 존재 여부 확인", description = "현재 로그인한 유저의 게임 존재 여부 및 최신 턴 날짜 반환")
    @GetMapping("/exists")
    public ResponseEntity<LocalDate> checkGameExists(@AuthenticationPrincipal CustomUserDetails user) {
        LocalDate latestTurnDate = gameService.checkGameExists(user.getUserId());
        if (latestTurnDate != null) {
            return ResponseEntity.ok(latestTurnDate);
        } else {
            return ResponseEntity.notFound().build();
        }
    }

    /**
     * 현재 턴의 뉴스 목록을 조회합니다.
     * 무료 뉴스는 전체 정보가, 유료 뉴스는 가격 정보만 제공됩니다.
     *
     * @param user 인증된 사용자 정보
     * @return 뉴스 목록
     */
    @Operation(summary = "현재 턴 뉴스 조회", description = "현재 턴의 뉴스 목록을 조회합니다. 유료 뉴스는 가격만 제공됩니다.")
    @GetMapping("/news")
    public ResponseEntity<List<NewsResponseDto>> getNewsForCurrentTurn(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(gameNewsService.getNewsForCurrentTurn(user.getUserId()));
    }

    @Operation(summary = "뉴스 기록 조회 (최신 10턴)", description = "지난 9턴의 모든 뉴스와 현재 턴의 공개된(무료 또는 구매한) 뉴스를 조회합니다.")
    @GetMapping("/news/archive")
    public ResponseEntity<List<NewsResponseDto>> getNewsArchive(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        return ResponseEntity.ok(gameNewsService.getNewsArchive(user.getUserId()));
    }

    @Operation(summary = "유료 뉴스 구매", description = "현재 턴의 유료 뉴스를 구매합니다. 턴당 한 번만 구매할 수 있습니다.")
    @PostMapping("/news/buy")
    public ResponseEntity<NewsResponseDto> buyNews(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody jooyeon.application.game.dto.request.BuyNewsRequestDto request
    ) {
        return ResponseEntity.ok(gameNewsService.buyNews(user.getUserId(), request.newsId()));
    }

    @Operation(summary = "뉴스 상세 조회", description = "접근 가능한 뉴스(과거, 무료, 구매한 유료)의 상세 내용을 조회합니다.")
    @GetMapping("/news/{newsId}")
    public ResponseEntity<NewsDetailResponseDto> getNewsDetails(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long newsId
    ) {
        return ResponseEntity.ok(gameNewsService.getNewsDetails(user.getUserId(), newsId));
    }
}
