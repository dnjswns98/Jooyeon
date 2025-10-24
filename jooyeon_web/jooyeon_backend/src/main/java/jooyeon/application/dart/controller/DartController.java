package jooyeon.application.dart.controller;

import jooyeon.application.dart.service.DartClient;
import jooyeon.application.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/dart")
@RequiredArgsConstructor
@Tag(name = "DART API", description = "금융감독원 전자공시(DART) API 연동")
public class DartController {

    private final StockRepository stocksRepository;
    private final DartClient dartClient;

    @GetMapping("/list")
    @Operation(summary = "공시 목록 조회", description = "DART 공시 목록 조회 API를 프록시합니다")
    public ResponseEntity<?> list(
            @Parameter(description = "종목코드(=stocks.stock_code)", example = "005930")
            @RequestParam String stockId,
            @Parameter(description = "시작일(YYYYMMDD, 기본=20000101)", example = "20000101")
            @RequestParam(required = false, defaultValue = "20000101") String bgn_de,
            @Parameter(description = "종료일(YYYYMMDD)", example = "20241231")
            @RequestParam(required = false) String end_de,
            @Parameter(description = "정렬 기준(date / corp)", example = "date")
            @RequestParam(required = false) String sort,
            @Parameter(description = "정렬 방법(asc / desc)", example = "desc")
            @RequestParam(required = false) String sort_mth,
            @Parameter(description = "페이지 번호(기본 1)", example = "1")
            @RequestParam(required = false) String page_no
    ) throws com.fasterxml.jackson.core.JsonProcessingException {
        if (!org.springframework.util.StringUtils.hasText(stockId)) {
            byte[] err = "{\"error\":\"stockId is required\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return ResponseEntity.badRequest()
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .contentLength(err.length)
                    .body(err);
        }

        var s = stocksRepository.findById(stockId).orElse(null);
        if (s == null || !org.springframework.util.StringUtils.hasText(s.getCompanyCode())) {
            var map = java.util.Map.of("error", "stock not found or company_code empty", "stockId", stockId);
            byte[] err = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(map);
            return ResponseEntity.status(404)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .contentLength(err.length)
                    .body(err);
        }

        String corpCode = s.getCompanyCode();
        var res = dartClient.fetchListJson(corpCode, bgn_de, end_de, sort, sort_mth, page_no);

        java.util.Map<String,Object> body = res.getBody();
        if (res.getStatusCode().is2xxSuccessful() && body != null) {
            Object statusVal = body.get("status");
            if (statusVal != null && "013".equals(String.valueOf(statusVal))) {
                body = new java.util.HashMap<>(body);
                body.put("list", java.util.Collections.emptyList());
            }
        }

        byte[] bytes = (body == null)
                ? new byte[0]
                : new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(body);

        return ResponseEntity.status(res.getStatusCode())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .contentLength(bytes.length)
                .body(bytes);
    }
}
