package jooyeon.application.kis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jooyeon.application.kis.service.KisMarketCapScheduler;

@RestController
@RequestMapping("/api/v1/admin/kis")
@RequiredArgsConstructor
@Tag(name = "KIS Admin", description = "KIS 관련 관리자/테스트 API")
public class KisAdminController {

    private final KisMarketCapScheduler scheduler;

    /** 예: POST /admin/kis/update-market-cap?limit=50 */
    @Operation(
            summary = "마켓캡 업데이트(테스트용)",
            description = "stocks 테이블 앞에서부터 N개에 대해 KIS 시세를 조회하고 market_cap/updated_at을 갱신합니다."
        )
        @ApiResponses({
            @ApiResponse(responseCode = "200", description = "업데이트 성공"),
            @ApiResponse(responseCode = "500", description = "서버 에러")
        })
    @PostMapping("/update-market-cap")
    public String update(@RequestParam(defaultValue = "20") int limit) {
        int n = scheduler.updateFirstN(limit);
        return "OK: updated " + n;
    }
}