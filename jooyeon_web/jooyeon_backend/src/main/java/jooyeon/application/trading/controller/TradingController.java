package jooyeon.application.trading.controller;

import io.swagger.v3.oas.annotations.Operation;
import jooyeon.application.trading.dto.event.OrderExecutedMessage;
import jooyeon.application.trading.dto.request.OfferRequestDto;
import jooyeon.application.trading.dto.response.OfferResponseDto;
import jooyeon.application.trading.dto.response.TradeResponseDto;
import jooyeon.application.trading.service.SettlementService;
import jooyeon.application.trading.service.TradingService;
import jooyeon.config.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/trading")
public class TradingController {

    private final TradingService tradingService;
    private final SettlementService settlementService;

    @Operation(summary = "주식 매수 주문")
    @PostMapping("/buy")
    public ResponseEntity<Map<String, String>> buy(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody OfferRequestDto request
    ) {
        tradingService.placeBuy(user.getUserId(), request);
        return ResponseEntity.ok(Map.of("message", "success"));
    }

    @Operation(summary = "주식 매도 주문")
    @PostMapping("/sell")
    public ResponseEntity<Map<String, String>> sell(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody OfferRequestDto request
    ) {
        tradingService.placeSell(user.getUserId(), request);
        return ResponseEntity.ok(Map.of("message", "success"));
    }

    @Operation(summary = "주문 취소")
    @PatchMapping("/{offerId}")
    public ResponseEntity<Map<String, String>> cancelOrder(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable UUID offerId
    ) {
        tradingService.cancelOrder(user.getUserId(), offerId);
        return ResponseEntity.ok(Map.of("message", "success"));
    }

    @Operation(
            summary = "종목별 대기 주문 내역 조회",
            description = "특정 종목에 대한 사용자의 대기 중인(OPEN, PATIAL) 주문 내역을 조회"
    )
    @GetMapping("/offers/open/{stockCode}")
    public ResponseEntity<List<OfferResponseDto>> getOpenOffersByStock(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable String stockCode
    ) {
        return ResponseEntity.ok(
                tradingService.getOpenOffersByStock(user.getUserId(), stockCode)
        );
    }

    @Operation(
            summary = "종목별 완료 주문 내역 조회",
            description = "특정 종목에 대한 사용자의 완료된(FILLED, CANCELLED) 주문 내역 조회"
    )
    @GetMapping("/offers/completed/{stockCode}")
    public ResponseEntity<List<OfferResponseDto>> getCompletedOrdersByStock(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable String stockCode
    ) {
        return ResponseEntity.ok(
                tradingService.getCompletedOffersByStock(user.getUserId(), stockCode)
        );
    }

    @Operation(summary = "모든 주문 내역 조회 (페이징/정렬)")
    @GetMapping("/offers")
    public ResponseEntity<Page<OfferResponseDto>> getAllOrders(
            @AuthenticationPrincipal CustomUserDetails user,
            @ParameterObject
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC)
            Pageable pageable
    ) {
        return ResponseEntity.ok(tradingService.getAllOffers(user.getUserId(), pageable));
    }


    @Operation(summary = "체결 내역 조회 (최신순, 페이징)")
    @GetMapping("/trades")
    public ResponseEntity<Page<TradeResponseDto>> getAllTrades(
            @AuthenticationPrincipal CustomUserDetails user,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(tradingService.getTradeHistory(user.getUserId(), pageable));
    }


    @Operation(summary = "테스트용 체결완료", description = "카프카 없이 Settlement 직통 호출 (가짜 메시지 주입)")
    @PostMapping("/order-executed")
    public Map<String, Object> simulateOrderExecuted(@RequestBody OrderExecutedMessage msg) {
        settlementService.applyExecution(msg);
        return Map.of("ok", true, "tradeId", msg.tradeId(), "offerId", msg.offerId());
    }
}
