package com.jooyeon.market.chart.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jooyeon.market.chart.dto.ChartDataDto;
import com.jooyeon.market.config.AppProperties;
import com.jooyeon.market.ingester.DbAuth;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * DB증권 차트 API 클라이언트
 */
@Slf4j
@Service
public class DbChartApiClient {
    
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;
    private final DbKeyManager dbKeyManager;
    // === Rate limiting (차트 조회 4 TPS → 최소 간격 250ms) ===
    private static final Object CHART_RATE_LOCK = new Object();
    private static volatile long nextAllowedChartMs = 0L;
    
    // DB증권 차트 API TR 코드
    private static final String TR_TICK_CHART = "CHARTTICK";      // 틱차트조회
    private static final String TR_MINUTE_CHART = "CHARTMIN";    // 분차트조회 
    private static final String TR_DAY_CHART = "CHARTDAY";       // 일차트조회
    private static final String TR_WEEK_CHART = "CHARTWEEK";      // 주차트조회
    private static final String TR_MONTH_CHART = "CHARTMONTH";     // 월차트조회
    
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    
    public DbChartApiClient(AppProperties appProperties, DbKeyManager dbKeyManager) {
        this.httpClient = HttpClient.newHttpClient();
        this.objectMapper = new ObjectMapper();
        this.appProperties = appProperties;
        this.dbKeyManager = dbKeyManager;
    }
    
    /**
     * 틱차트 조회
     */
    public ChartDataDto.ChartResponse getTickChart(String symbol, LocalDate date, int count) {
        return getChart(TR_TICK_CHART, symbol, "T", 1, date, date, count);
    }
    
    /**
     * 분차트 조회
     */
    public ChartDataDto.ChartResponse getMinuteChart(String symbol, int interval, LocalDate fromDate, LocalDate toDate, int count) {
        return getChart(TR_MINUTE_CHART, symbol, "m", interval, fromDate, toDate, count);
    }

    /**
     * 분차트 조회(페이지네이션 처리): API의 단건 제한(예: 2000건)을 넘어 전체 범위를 수집
     */
    public ChartDataDto.ChartResponse getMinuteChartPaged(String symbol, int interval, LocalDate fromDate, LocalDate toDate, int countPerRequest) {
        try {
            // 정방향 페이징: from → to로 전진하면서 누적 수집
            java.util.ArrayList<ChartDataDto.ChartData> all = new java.util.ArrayList<>();

            LocalDate currentFrom = fromDate;
            LocalDate currentTo = toDate;
            int guard = 0;

            while (!currentFrom.isAfter(currentTo) && guard < 400) { // 안전 가드 상향
                ChartDataDto.ChartResponse resp = getChart(
                    TR_MINUTE_CHART, symbol, "m", interval, currentFrom, currentTo, countPerRequest
                );

                if (resp == null || resp.getOutput() == null || resp.getOutput().isEmpty()) {
                    // 더 이상 데이터가 없으면 종료
                    break;
                }

                // 응답 누적 (중복 제거는 저장 단계에서 시간 파티션 기준으로 자연스럽게 흡수되지만,
                // 여기서도 간단히 날짜 기준으로 전진할 latest 계산만 사용)
                all.addAll(resp.getOutput());

                // 응답 내 가장 최신 날짜 기준으로 from 전진
                LocalDate latest = resp.getOutput().stream()
                    .map(d -> safeParseDate(d.getDate()))
                    .filter(java.util.Objects::nonNull)
                    .max(java.util.Comparator.naturalOrder())
                    .orElse(null);

                if (latest == null) {
                    break;
                }

                LocalDate nextFrom = latest.plusDays(1);
                if (nextFrom.isAfter(currentFrom)) {
                    currentFrom = nextFrom; // 윈도우 전진
                } else {
                    // 안전장치: 진행이 없으면 하루 전진
                    currentFrom = currentFrom.plusDays(1);
                }

                guard++;
            }

            ChartDataDto.ChartResponse merged = new ChartDataDto.ChartResponse();
            merged.setOutput(all);
            merged.setRspCd("0000");
            merged.setRspMsg("OK");
            return merged;
        } catch (Exception e) {
            log.error("분차트 페이지네이션 조회 실패: symbol={}, interval={}, from={}, to={}", symbol, interval, fromDate, toDate, e);
            throw new RuntimeException("분차트 페이지네이션 조회 실패", e);
        }
    }

    // yyyyMMdd 문자열을 안전하게 LocalDate로 변환
    private LocalDate safeParseDate(String yyyymmdd) {
        try {
            if (yyyymmdd == null || yyyymmdd.isEmpty()) return null;
            return LocalDate.parse(yyyymmdd, DATE_FORMAT);
        } catch (Exception ex) {
            return null;
        }
    }
    
    /**
     * 일차트 조회
     */
    public ChartDataDto.ChartResponse getDayChart(String symbol, LocalDate fromDate, LocalDate toDate, int count) {
        return getChart(TR_DAY_CHART, symbol, "D", 1, fromDate, toDate, count);
    }
    
    /**
     * 주차트 조회
     */
    public ChartDataDto.ChartResponse getWeekChart(String symbol, LocalDate fromDate, LocalDate toDate, int count) {
        return getChart(TR_WEEK_CHART, symbol, "W", 1, fromDate, toDate, count);
    }
    
    /**
     * 월차트 조회
     */
    public ChartDataDto.ChartResponse getMonthChart(String symbol, LocalDate fromDate, LocalDate toDate, int count) {
        return getChart(TR_MONTH_CHART, symbol, "M", 1, fromDate, toDate, count);
    }
    
    /**
     * 연차트 조회 (월 엔드포인트 + 연 주기 코드 사용)
     */
    public ChartDataDto.ChartResponse getYearChart(String symbol, LocalDate fromDate, LocalDate toDate, int count) {
        return getChart(TR_MONTH_CHART, symbol, "Y", 1, fromDate, toDate, count);
    }
    
    private ChartDataDto.ChartResponse getChart(String trCode, String symbol, String period, int interval, 
                                              LocalDate fromDate, LocalDate toDate, int count) {
        try {
            // DB증권 인증 토큰 획득
            String[] keys = dbKeyManager.getNextKey();
            String appKey = keys[0];
            String appSecret = keys[1];
            
            DbAuth.AccessToken token = DbAuth.getOrIssueToken(
                appProperties.db().baseUrl(), appKey, appSecret);
            
            // API 요청 URL 생성
            String url = buildChartApiUrl(trCode, symbol, period, interval, fromDate, toDate, count);
            
            // 차트 API 쓰로틀링 (4 TPS 보장)
            throttleChartRequests(250L);

            // HTTP 요청 생성 (새로운 API 구조 - POST + JSON Body)
            String jsonBody = objectMapper.writeValueAsString(
                buildRequestBody(symbol, period, interval, fromDate, toDate, count)
            );

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("content-type", "application/json; charset=utf-8")
                .header("authorization", "Bearer " + token.token)
                .header("cont_yn", "N")
                // .header("cont_key", "")      // 연속조회 사용시 설정
                // .header("mac_address", "")   // 법인 계정 사용시 설정
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();
            
            // API 호출
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            // 응답 로깅 (과도한 로그 방지: 최대 1000자)
            String respBody = response.body() == null ? "" : response.body();
            String preview = respBody.length() > 1000 ? respBody.substring(0, 1000) + "..." : respBody;
            log.info("DB 차트 OpenAPI 응답: symbol={}, period={}, status={}, bodyPreview={}",
                symbol, period, response.statusCode(), preview);
            
            if (response.statusCode() != 200) {
                log.error("DB증권 차트 API 호출 실패: status={}, body={}", response.statusCode(), response.body());
                throw new RuntimeException("DB증권 차트 API 호출 실패: " + response.statusCode());
            }
            
            // 응답 파싱
            ChartDataDto.ChartResponse chartResponse = objectMapper.readValue(
                response.body(), ChartDataDto.ChartResponse.class);
            
            log.info("차트 데이터 조회 완료: symbol={}, period={}, count={}", 
                symbol, period, chartResponse.getOutput() != null ? chartResponse.getOutput().size() : 0);
            
            return chartResponse;
            
        } catch (Exception e) {
            log.error("차트 데이터 조회 중 오류 발생: symbol={}, period={}", symbol, period, e);
            throw new RuntimeException("차트 데이터 조회 실패", e);
        }
    }
    
    private String buildChartApiUrl(String trCode, String symbol, String period, int interval,
                                  LocalDate fromDate, LocalDate toDate, int count) {
        StringBuilder url = new StringBuilder(appProperties.db().baseUrl());
        
        // 새로운 API 엔드포인트 매핑
        switch (period) {
            case "D" -> url.append("/api/v1/quote/kr-chart/day");
            case "W" -> url.append("/api/v1/quote/kr-chart/week");
            case "M" -> url.append("/api/v1/quote/kr-chart/month");
            case "Y" -> url.append("/api/v1/quote/kr-chart/month"); // 연차트는 월 엔드포인트 사용
            case "m" -> url.append("/api/v1/quote/kr-chart/min");
            case "T" -> url.append("/api/v1/quote/kr-chart/tick");
            default -> throw new IllegalArgumentException("지원하지 않는 차트 타입: " + period);
        }
        
        // 새로운 API는 POST JSON Body로 파라미터 전달하므로 URL에는 쿼리 미포함
        return url.toString();
    }

    private Map<String, Object> buildRequestBody(String symbol, String period, int interval,
                                                  LocalDate fromDate, LocalDate toDate, int count) {
        Map<String, Object> body = new java.util.HashMap<>();

        // 공통 입력 (In 오브젝트 형태 가정)
        Map<String, Object> in = new java.util.HashMap<>();
        in.put("InputOrgAdjPrc", "1"); // 수정주가 사용
        in.put("InputCondMrktDivCode", "UJ"); // 통합 시세

        // 종목코드: U- 접두어 붙이기
        String unifiedSymbol = symbol.startsWith("U-") ? symbol : ("U-" + symbol);
        in.put("InputIscd1", unifiedSymbol);

        in.put("InputDate1", fromDate.format(DATE_FORMAT));

        // 차트 타입별 특화 필드 설정
        switch (period) {
            case "T" -> {
                // 틱차트 전용 필드
                in.put("dataCnt", "2000"); // 호출건수 (최대 2000건)
                in.put("InputDivXtick", "1");
            }
            case "m" -> {
                // 분차트 전용 필드
                in.put("dataCnt", String.valueOf(count)); // 호출건수 (최대 2000건)
                in.put("InputDivXtick", String.valueOf(interval * 60)); // 1, 5, 15, 30, 60
                in.put("InputDate2", toDate.format(DATE_FORMAT)); // 분차트도 조회 상한일 설정
            }
            case "D" -> {
                // 일차트 전용 필드
                in.put("InputDate2", toDate.format(DATE_FORMAT));
            }
            case "W" -> {
                // 주차트 전용 필드
                in.put("InputDate2", toDate.format(DATE_FORMAT));
                in.put("InputPeriodDivCode", "W");
            }
            case "M" -> {
                // 월차트 전용 필드
                // InputDate1: 해당 월의 1일, InputDate2: 해당 월의 마지막 날
                // 범위 조회 시 시작 월의 1일과 종료 월의 마지막 날로 설정
                LocalDate monthStart = fromDate.withDayOfMonth(1);
                LocalDate monthEnd = toDate.withDayOfMonth(toDate.lengthOfMonth());
                in.put("InputDate1", monthStart.format(DATE_FORMAT));
                in.put("InputDate2", monthEnd.format(DATE_FORMAT));
                in.put("InputPeriodDivCode", "M");
            }
            case "Y" -> {
                // 연차트 전용 필드
                // InputDate1: 해당 년도의 1월 1일, InputDate2: 해당 년도의 12월 31일
                // 범위 조회 시 시작 년도의 1월 1일과 종료 년도의 12월 31일로 설정
                LocalDate yearStart = fromDate.withDayOfYear(1);
                LocalDate yearEnd = toDate.withMonth(12).withDayOfMonth(31);
                in.put("InputDate1", yearStart.format(DATE_FORMAT));
                in.put("InputDate2", yearEnd.format(DATE_FORMAT));
                in.put("InputPeriodDivCode", "Y");
            }
            default -> {
                log.warn("지원하지 않는 차트 타입: {}", period);
            }
        }

        body.put("In", in);
        return body;
    }

    private void throttleChartRequests(long minIntervalMs) {
        long waitMs = 0L;
        long now = System.currentTimeMillis();
        synchronized (CHART_RATE_LOCK) {
            if (now < nextAllowedChartMs) {
                waitMs = nextAllowedChartMs - now;
            }
            long base = (waitMs > 0) ? nextAllowedChartMs : now;
            nextAllowedChartMs = base + minIntervalMs;
        }
        if (waitMs > 0) {
            try { Thread.sleep(waitMs); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        }
    }
    
}
