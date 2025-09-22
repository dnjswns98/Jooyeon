package jooyeon.application.kis.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jooyeon.application.kis.service.KisFinanceCacheService;
import jooyeon.application.kis.service.KisFinanceClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/kis")
@RequiredArgsConstructor
@Tag(name = "KIS Finance", description = "KIS API 재무제표 조회 (대차대조표, 손익계산서)")
public class KisFinanceController {

    private final KisFinanceClient client;
    private final KisFinanceCacheService cache;

    @GetMapping("/balance-sheet")
    @Operation(
            summary = "대차대조표 조회",
            description = "국내주식 대차대조표를 KIS API로 조회합니다. "
                    + "Redis 캐시에 당일 데이터가 있으면 캐시를 반환하고, 없거나 만료되었으면 KIS API를 호출 후 캐싱합니다."
    )
    public ResponseEntity<String> balanceSheet(
            @Parameter(description = "재무 단위 코드(년:0, 분기:1)", example = "0", required = true)
            @RequestParam("unit") String unit,

            @Parameter(description = "종목 코드(6자리)", example = "005930", required = true)
            @RequestParam("stock_code") String stockCode
    ) {
        validate(unit, stockCode);
        String cached = cache.getIfToday("balance", unit, stockCode);
        if (cached != null) return ResponseEntity.ok(cached);

        String body = client.getBalanceSheet(unit, stockCode);
        if (isSuccess(body)) {
            cache.put("balance", unit, stockCode, body);
        }
        return ResponseEntity.ok(body);
    }

    @GetMapping("/income-statement")
    @Operation(
            summary = "손익계산서 조회",
            description = "국내주식 손익계산서를 KIS API로 조회합니다. "
                    + "Redis 캐시에 당일 데이터가 있으면 캐시를 반환하고, 없거나 만료되었으면 KIS API를 호출 후 캐싱합니다."
    )
    public ResponseEntity<String> incomeStatement(
            @Parameter(description = "재무 단위 코드(년:0, 분기:1)", example = "0", required = true)
            @RequestParam("unit") String unit,

            @Parameter(description = "종목 코드(6자리)", example = "005930", required = true)
            @RequestParam("stock_code") String stockCode
    ) {
        validate(unit, stockCode);
        String cached = cache.getIfToday("income", unit, stockCode);
        if (cached != null) return ResponseEntity.ok(cached);

        String body = client.getIncomeStatement(unit, stockCode);
        if (isSuccess(body)) {
            cache.put("income", unit, stockCode, body);
        }
        return ResponseEntity.ok(body);
    }

    private void validate(String unit, String stockCode) {
        if (!StringUtils.hasText(unit) || !StringUtils.hasText(stockCode)) {
            throw new IllegalArgumentException("unit, stock_code는 필수입니다.");
        }
    }

    private boolean isSuccess(String json) {
        return json != null && json.contains("\"rt_cd\":\"0\"");
    }
}