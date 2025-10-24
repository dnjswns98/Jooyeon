package com.jooyeon.market.candle.web;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import com.jooyeon.market.chart.dto.ChartDataDto;
import com.jooyeon.market.chart.service.ChartDataHdfsStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Comparator;

@RestController
@RequiredArgsConstructor
@RequestMapping("/stock/candles")
public class CandleController {

    private final ChartDataHdfsStorage hdfsStorage;
    private final JsonFactory jsonFactory = new  JsonFactory();
    
    /**
     * flink 실시간 캔들과 @chart/ 과거 캔들을 병합
     * 우선순위: @chart/ DB API 데이터 > flink 실시간 캔들
     * 
     * DB API 데이터가 있으면 우선 사용, 없으면 Flink 데이터 사용
     */
    private List<ChartDataDto.StandardCandle> mergeCandleData(String symbol, String chartType, LocalDate fromDate, LocalDate toDate) {
        // 모든 캔들 데이터 조회 (flink + @chart/ 혼합)
        List<ChartDataDto.StandardCandle> allCandles = hdfsStorage.getChartData(symbol, chartType, fromDate, toDate);
        
        // DB API 데이터 우선, 없으면 Flink 데이터 사용
        Map<Long, ChartDataDto.StandardCandle> mergedCandles = new LinkedHashMap<>();
        ZoneId zone = ZoneId.of("Asia/Seoul");
        
        for (ChartDataDto.StandardCandle candle : allCandles) {
            long timestamp = candle.getTimestamp().atZone(zone).toInstant().toEpochMilli();
            
            // 같은 시간대의 캔들이 이미 있는지 확인
            ChartDataDto.StandardCandle existingCandle = mergedCandles.get(timestamp);
            
            if (existingCandle == null) {
                // 해당 시간대의 첫 번째 캔들
                mergedCandles.put(timestamp, candle);
            } else {
                // 같은 시간대의 캔들이 이미 있음 - DB API 데이터 우선
                boolean shouldReplace = false;
                
                // DB API 데이터 우선순위 판단
                // DB API 데이터는 일반적으로 isFinal=true이고 wm이 없거나 작음
                // Flink 데이터는 isFinal=false이고 wm이 큼
                
                if (candle.getIsFinal() != null && existingCandle.getIsFinal() != null) {
                    if (candle.getIsFinal() && !existingCandle.getIsFinal()) {
                        // 새 캔들이 완성된 DB API 데이터, 기존이 Flink 데이터
                        shouldReplace = true;
                    } else if (!candle.getIsFinal() && existingCandle.getIsFinal()) {
                        // 새 캔들이 Flink 데이터, 기존이 완성된 DB API 데이터
                        shouldReplace = false;
                    } else {
                        // 둘 다 같은 isFinal 상태면 wm 값으로 판단 (더 최신 데이터)
                        if (candle.getWm() != null && existingCandle.getWm() != null) {
                            shouldReplace = candle.getWm() > existingCandle.getWm();
                        } else if (candle.getWm() != null && existingCandle.getWm() == null) {
                            // 새 캔들에 wm이 있고 기존에 없으면 교체 (Flink 데이터)
                            shouldReplace = true;
                        } else if (candle.getWm() == null && existingCandle.getWm() != null) {
                            // 새 캔들에 wm이 없고 기존에 있으면 유지 (DB API 데이터)
                            shouldReplace = false;
                        }
                    }
                } else {
                    // isFinal 정보가 없는 경우 wm 값으로 판단
                    if (candle.getWm() != null && existingCandle.getWm() != null) {
                        shouldReplace = candle.getWm() > existingCandle.getWm();
                    } else if (candle.getWm() != null && existingCandle.getWm() == null) {
                        shouldReplace = true; // Flink 데이터로 교체
                    } else if (candle.getWm() == null && existingCandle.getWm() != null) {
                        shouldReplace = false; // DB API 데이터 유지
                    }
                }
                
                if (shouldReplace) {
                    mergedCandles.put(timestamp, candle);
                }
            }
        }
        
        // 시간순 정렬
        List<ChartDataDto.StandardCandle> result = new ArrayList<>(mergedCandles.values());
        result.sort(Comparator.comparing(ChartDataDto.StandardCandle::getTimestamp));
        
        return result;
    }

    @GetMapping("/cutoff")
    public Map<String, Long> cutoff() {
        // HDFS 기반: 별도 커트오프 미제공 → 0 반환
        return Map.of("cutoff", 0L);
    }

    /** NDJSON 전체 스트리밍: from(기본 0) → now, HDFS 기반 */
    @GetMapping(value = "/stream", produces = "application/x-ndjson")
    public StreamingResponseBody stream(
            @RequestParam String symbol,
            @RequestParam String tf,
            @RequestParam(required = false) Long from,
            @RequestParam(required = false) Boolean includePartial
    ) {
        return (OutputStream os) -> {
            try (JsonGenerator gen = jsonFactory.createGenerator(os)) {
                LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
                String chartType = mapTf(tf);
                LocalDate start = (from == null || from <= 0)
                    ? defaultFromDateFor(chartType, today)
                    : LocalDate.ofEpochDay(from / 86_400_000L);
                List<ChartDataDto.StandardCandle> rows = mergeCandleData(symbol, chartType, start, today);
                final boolean wantPartial = Boolean.TRUE.equals(includePartial);
                for (int i = 0; i < rows.size(); i++) {
                    ChartDataDto.StandardCandle c = rows.get(i);
                    long ts = c.getTimestamp().atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli();
                    long windowMs = timeframeMillis(tf);
                    boolean isLast = (i == rows.size() - 1);
                    boolean srcFinal = (c.getIsFinal() != null ? c.getIsFinal() : true);
                    if (!wantPartial && !srcFinal) continue; // 부분 캔들 제외
                    boolean forcePartial = wantPartial && ("D".equals(tf) || "M".equals(tf) || "Y".equals(tf)) && isLast;
                    boolean isFinalOut = forcePartial ? false : srcFinal;
                    gen.writeStartObject();
                    gen.writeStringField("symbol", c.getSymbol());
                    gen.writeStringField("timeframe", tf);
                    gen.writeNumberField("windowStart", ts);
                    gen.writeNumberField("windowEnd", ts + windowMs);
                    gen.writeNumberField("open", c.getOpen());
                    gen.writeNumberField("high", c.getHigh());
                    gen.writeNumberField("low", c.getLow());
                    gen.writeNumberField("close", c.getClose());
                    gen.writeNumberField("volume", c.getVolume());
                    gen.writeBooleanField("isFinal", isFinalOut);
                    gen.writeNumberField("wm", c.getWm() != null ? c.getWm() : 0);
                    gen.writeEndObject();
                    gen.writeRaw('\n');
                    gen.flush();
                }
                gen.flush();
            }
        };
    }

    @GetMapping("/page")
    public List<Map<String, Object>> page(
            @RequestParam String symbol,
            @RequestParam String tf,
            @RequestParam String to,
            @RequestParam int count,
            @RequestParam(required = false, defaultValue = "false") boolean includePartial
    ) {
        LocalDate toDate = LocalDate.parse(to);
        String chartType = mapTf(tf);
        LocalDate fromDate = defaultFromDateFor(chartType, toDate);
        List<ChartDataDto.StandardCandle> rows = mergeCandleData(symbol, chartType, fromDate, toDate);
        // 최신 기준 count개만 반환
        int fromIdx = Math.max(0, rows.size() - count);
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        ZoneId zone = ZoneId.of("Asia/Seoul");
        long windowMs = timeframeMillis(tf);
        for (int i = fromIdx; i < rows.size(); i++) {
            ChartDataDto.StandardCandle c = rows.get(i);
            long ts = c.getTimestamp().atZone(zone).toInstant().toEpochMilli();
            out.add(Map.ofEntries(
                Map.entry("symbol", c.getSymbol()),
                Map.entry("timeframe", tf),
                Map.entry("windowStart", ts),
                Map.entry("windowEnd", ts + windowMs),
                Map.entry("open", c.getOpen()),
                Map.entry("high", c.getHigh()),
                Map.entry("low", c.getLow()),
                Map.entry("close", c.getClose()),
                Map.entry("volume", c.getVolume()),
                Map.entry("isFinal", c.getIsFinal() != null ? c.getIsFinal() : true),
                Map.entry("wm", c.getWm() != null ? c.getWm() : 0)
            ));
        }
        return out;
    }

    @GetMapping(value = "/page-ndjson", produces = "application/x-ndjson")
    public StreamingResponseBody pageNdjson(
            @RequestParam String symbol,
            @RequestParam String tf,
            @RequestParam String to,
            @RequestParam int count,
            @RequestParam(required = false, defaultValue = "false") boolean includePartial
    ) {
        LocalDate toDate = LocalDate.parse(to);
        String chartType = mapTf(tf);
        LocalDate fromDate = defaultFromDateFor(chartType, toDate);
        ZoneId zone = ZoneId.of("Asia/Seoul");
        long windowMs = timeframeMillis(tf);
        return (OutputStream os) -> {
            try (JsonGenerator gen = jsonFactory.createGenerator(os)) {
                List<ChartDataDto.StandardCandle> rows = mergeCandleData(symbol, chartType, fromDate, toDate);
                final boolean wantPartial = Boolean.TRUE.equals(includePartial);
                int fromIdx = Math.max(0, rows.size() - count);
                for (int i = fromIdx; i < rows.size(); i++) {
                    ChartDataDto.StandardCandle c = rows.get(i);
                    long ts = c.getTimestamp().atZone(zone).toInstant().toEpochMilli();
                    boolean isLast = (i == rows.size() - 1);
                    boolean srcFinal = (c.getIsFinal() != null ? c.getIsFinal() : true);
                    if (!wantPartial && !srcFinal) continue; // 부분 캔들 제외
                    boolean forcePartial = wantPartial && ("D".equals(tf) || "M".equals(tf) || "Y".equals(tf)) && isLast;
                    boolean isFinalOut = forcePartial ? false : srcFinal;
                    gen.writeStartObject();
                    gen.writeStringField("symbol", c.getSymbol());
                    gen.writeStringField("timeframe", tf);
                    gen.writeNumberField("windowStart", ts);
                    gen.writeNumberField("windowEnd", ts + windowMs);
                    gen.writeNumberField("open", c.getOpen());
                    gen.writeNumberField("high", c.getHigh());
                    gen.writeNumberField("low", c.getLow());
                    gen.writeNumberField("close", c.getClose());
                    gen.writeNumberField("volume", c.getVolume());
                    gen.writeBooleanField("isFinal", isFinalOut);
                    gen.writeNumberField("wm", c.getWm() != null ? c.getWm() : 0);
                    gen.writeEndObject();
                    gen.writeRaw('\n');
                    gen.flush();
                }
                gen.flush();
            }
        };
    }

    /**
     * TF별 기본 조회 시작일 계산
     * - 1분: 최근 7일
     * - 5분~60분: 최근 30일
     * - 일(D): 최근 2년
     * - 주(W): 최근 5년
     * - 월(M): 최근 20년
     * - 년(Y): 최근 100년
     */
    private static LocalDate defaultFromDateFor(String chartType, LocalDate toDate) {
        return switch (chartType) {
            case "1m" -> toDate.minusDays(1);      // 1분: 7일치
            case "5m", "15m", "30m", "60m" -> toDate.minusDays(7);  // 5분~60분: 30일치
            case "D" -> toDate.minusMonths(6);      // 일: 2년치
            case "W" -> toDate.minusYears(1);      // 주: 5년치
            case "M" -> toDate.minusYears(5);     // 월: 20년치
            case "Y" -> toDate.minusYears(30);    // 년: 100년치
            default -> toDate.minusDays(1);       // 기타: 30일치
        };
    }


    private static String mapTf(String tf) {
        return switch (tf) {
            case "1m","5m","15m","30m","60m","D","W","M","Y","1s" -> tf;
            case "1d","1D" -> "D";
            case "1w","1W" -> "W";
            case "1mo","1MO" -> "M";
            case "1y","1Y" -> "Y";
            default -> tf; // 그대로 사용
        };
    }

    private static long timeframeMillis(String tf) {
        return switch (tf) {
            case "1m" -> 60_000L;
            case "5m" -> 5 * 60_000L;
            case "15m" -> 15 * 60_000L;
            case "30m" -> 30 * 60_000L;
            case "60m" -> 60 * 60_000L;
            case "1s" -> 1_000L;
            case "D","1d","1D" -> 24 * 60 * 60_000L;
            case "W","1w","1W" -> 7 * 24 * 60 * 60_000L;
            case "M","1mo","1MO" -> 30L * 24 * 60 * 60_000L;
            case "Y","1y","1Y" -> 365L * 24 * 60 * 60_000L;
            default -> 60_000L;
        };
    }
}
