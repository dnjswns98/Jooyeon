package jooyeon.application.stock.controller;

import jooyeon.application.stock.dto.StockInfoResponseDto;
import jooyeon.application.stock.service.StockService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/stock")
public class StockController {

    private final StockService stockService;

    @GetMapping("/{stockCode}")
    public ResponseEntity<StockInfoResponseDto> getStockInfo(@PathVariable String stockCode) {
        StockInfoResponseDto stockInfo = stockService.getStockInfo(stockCode);
        return ResponseEntity.ok(stockInfo);
    }
}
