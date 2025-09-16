package jooyeon.application.stock.controller;

import io.swagger.v3.oas.annotations.Operation;
import jooyeon.application.stock.dto.StockInfoResponseDto;
import jooyeon.application.stock.service.StockService;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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
            @PageableDefault(size = 20, sort = "stockCode")
            Pageable pageable
    ) {
        return ResponseEntity.ok(stockService.getStockList(pageable));
    }
}
