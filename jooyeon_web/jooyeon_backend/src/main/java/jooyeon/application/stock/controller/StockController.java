package jooyeon.application.stock.controller;

import jooyeon.application.stock.dto.request.NewsSearchRequestDto;
import jooyeon.application.stock.dto.response.NewsSearchResponseDto;
import io.swagger.v3.oas.annotations.Operation;
import jooyeon.application.stock.dto.response.HoldingResponseDto;
import jooyeon.application.stock.dto.response.StockInfoResponseDto;
import jooyeon.application.stock.entity.Stocks.StockStatus;
import jooyeon.application.stock.entity.Stocks.ExchangeCode;
import jooyeon.application.stock.service.StockService;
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

import java.util.Optional;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/stock")
public class StockController {

    private final StockService stockService;

    @Operation(summary = "주식 상세", description = "지정한 종목의 상세보기")
    @GetMapping("/{stockCode}")
    public ResponseEntity<StockInfoResponseDto> getStockInfo(@PathVariable String stockCode) {
        StockInfoResponseDto stockInfo = stockService.getStockInfo(stockCode);
        return ResponseEntity.ok(stockInfo);
    }

    @Operation(summary = "주식 목록", description = "주식 목록 보기")
    @GetMapping("/")
    public ResponseEntity<Page<StockInfoResponseDto>> getStockList(
            @ParameterObject
            @PageableDefault(size = 20, sort = "marketCap", direction = Sort.Direction.DESC)
            Pageable pageable
    ) {
        return ResponseEntity.ok(stockService.getStockList(pageable));
    }

    @Operation(summary = "종목 검색", description = "이름/코드로 종목을 검색합니다. 선택적으로 거래소/상태로 필터링 가능합니다.")
    @GetMapping("/search")
    public ResponseEntity<Page<StockInfoResponseDto>> search(
            @RequestParam(required = false) String q,                         // 키워드 (이름/코드)
            @RequestParam(required = false) ExchangeCode exchange,           // KOSPI/KOSDAQ
            @RequestParam(required = false) StockStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "name,asc") String sort             // 예: name,asc | stockCode,asc | listDate,desc
    ) {
        Page<StockInfoResponseDto> result =
                stockService.searchStocks(q, exchange, status, page, size, sort);
        return ResponseEntity.ok(result);
    }

    @Operation(summary = "뉴스 검색", description = "회사 이름으로 뉴스를 검색합니다.")
    @PostMapping("/news/search")
    public ResponseEntity<NewsSearchResponseDto> searchNews(
            @RequestBody NewsSearchRequestDto request
    ) {
        return ResponseEntity.ok(stockService.searchNews(request));
    }

    @Operation(summary = "보유 주식 전체 조회", description = "로그인한 사용자의 보유 주식 전체 목록을 페이지네이션으로 조회합니다.")
    @GetMapping("/holdings")
    public ResponseEntity<Page<HoldingResponseDto>> getMyHoldings(
            @AuthenticationPrincipal CustomUserDetails user,
            @ParameterObject
            @PageableDefault(size = 20, sort = "stockCode") Pageable pageable
    ) {
        return ResponseEntity.ok(
                stockService.getMyHoldings(user.getUserId(), pageable)
        );
    }

    @Operation(summary = "보유 주식 검색")
    @GetMapping("/holdings/search")
    public ResponseEntity<Page<HoldingResponseDto>> searchMyHoldings(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(required = false) String q,
            @ParameterObject
            @PageableDefault(size = 20, sort = "stockCode") Pageable pageable
    ) {
        return ResponseEntity.ok(stockService.searchMyHoldings(user.getUserId(), q, pageable));
    }

    @Operation(summary = "해당 보유 주식 상세")
    @GetMapping("/holdings/{stockCode}")
    public ResponseEntity<HoldingResponseDto> getHoldingDetail(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable String stockCode
    ) {
        return stockService.getHoldingDetail(user.getUserId(), stockCode)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
