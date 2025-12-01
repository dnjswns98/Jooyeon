package com.jooyeon.market.chart.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jooyeon.market.chart.dto.ChartDataDto;
import com.jooyeon.market.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * 차트 데이터 스케줄러 서비스
 * 매일 한국시간 01:00에 실행되어 과거 차트 데이터를 수집/저장
 */
@Slf4j
@Service
public class ChartDataSchedulerService {
    
    private final DbChartApiClient dbChartApiClient;
    private final ChartDataProcessor chartDataProcessor;
    private final ChartDataHdfsStorage hdfsStorage;
    private final TickToSecondAggregator tickToSecondAggregator;
    private final DbKeyManager dbKeyManager;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    // 1975년 1월 1일부터 현재까지의 기간 계산 헬퍼 메소드들
    private static final LocalDate START_DATE_1975 = LocalDate.of(1975, 1, 1);

    private static int getYearsSince1975() {
        return (int) ChronoUnit.YEARS.between(START_DATE_1975, LocalDate.now()) + 1;
    }
    
    private static int getMonthsSince1975() {
        return (int) ChronoUnit.MONTHS.between(START_DATE_1975, LocalDate.now()) + 1;
    }
    
    private static int getWeeksSince1975() {
        return (int) ChronoUnit.WEEKS.between(START_DATE_1975, LocalDate.now()) + 1;
    }
    
    private static int getDaysSince1975() {
        return (int) ChronoUnit.DAYS.between(START_DATE_1975, LocalDate.now()) + 1;
    }

    // 차트 타입별 설정
    private static final List<ChartConfig> CHART_CONFIGS = Arrays.asList(
        // 장기 차트
        new ChartConfig("Y", "연차트", getYearsSince1975(), ChronoUnit.YEARS),   // 년: 그대로 (1975년부터)
        new ChartConfig("M", "월차트", 24, ChronoUnit.YEARS),                    // 월: 2000년부터 (24년)
        // new ChartConfig("W", "주차트", 14, ChronoUnit.YEARS),                    // 주: 2015년부터 (9년) - 주석 처리
        new ChartConfig("D", "일차트", 9, ChronoUnit.YEARS),                    // 일: 9년치
        
        // 중기 차트 (수집 비활성화)
        // new ChartConfig("60m", "60분차트", 1, ChronoUnit.YEARS),                // 분단위: 1년치 - 주석 처리
        // new ChartConfig("30m", "30분차트", 1, ChronoUnit.YEARS),                // 분단위: 1년치 - 주석 처리
        // new ChartConfig("15m", "15분차트", 1, ChronoUnit.YEARS),                // 분단위: 1년치 - 주석 처리
        // new ChartConfig("5m", "5분차트", 1, ChronoUnit.YEARS),                 // 분단위: 1년치 - 주석 처리
        new ChartConfig("1m", "1분차트", 6, ChronoUnit.MONTHS),                 // 1분: 6개월
        
        // 단기 차트
        new ChartConfig("1s", "1초차트", 1, ChronoUnit.DAYS)                    // 1초: 1일치 (3일 → 1일로 변경)
    );
    
    private static class ChartConfig {
        final String type;
        final String name;
        final int defaultPeriod;
        final ChronoUnit unit;
        
        ChartConfig(String type, String name, int defaultPeriod, ChronoUnit unit) {
            this.type = type;
            this.name = name;
            this.defaultPeriod = defaultPeriod;
            this.unit = unit;
        }
    }
    
    
    
    private List<String> stockSymbols;
    
    public ChartDataSchedulerService(
            DbChartApiClient dbChartApiClient,
            ChartDataProcessor chartDataProcessor, 
            ChartDataHdfsStorage hdfsStorage,
            TickToSecondAggregator tickToSecondAggregator,
            DbKeyManager dbKeyManager,
            AppProperties appProperties) {
        this.dbChartApiClient = dbChartApiClient;
        this.chartDataProcessor = chartDataProcessor;
        this.hdfsStorage = hdfsStorage;
        this.tickToSecondAggregator = tickToSecondAggregator;
        this.dbKeyManager = dbKeyManager;
        this.appProperties = appProperties;
        this.objectMapper = new ObjectMapper();
    }
    
    @PostConstruct
    public void init() {
        loadStockSymbols();
        log.info("차트 데이터 스케줄러 초기화 완료: 종목 수={}", stockSymbols.size());
        
        // 첫 실행: 애플리케이션 시작 시 차트 데이터 수집 실행 (비동기)
        log.info("첫 실행 - 차트 데이터 수집 시작 (비동기)");
        CompletableFuture.runAsync(() -> {
            try {
                collectDailyChartData();
            } catch (Exception e) {
                log.error("첫 실행 차트 데이터 수집 실패", e);
            }
        });
    }

    /**
     * 매일 한국시간 00:50에 DB증권 토큰 사전 발급 (모든 키 순회)
     */
    @Scheduled(cron = "0 50 0 * * ?", zone = "Asia/Seoul")
    public void preIssueDbTokens() {
        try {
            int keyCount = dbKeyManager.getKeyCount();
            log.info("DB 토큰 사전 발급 시작: keyCount={}", keyCount);
            for (int i = 0; i < keyCount; i++) {
                String[] key = dbKeyManager.getKeyByIndex(i);
                try {
                    com.jooyeon.market.ingester.DbAuth.AccessToken t =
                        com.jooyeon.market.ingester.DbAuth.getOrIssueToken(
                            appProperties.db().baseUrl(), key[0], key[1]);
                    log.info("DB 토큰 사전 발급 완료: index={}, expiresInSec={}", i, t.expireIn);
                } catch (com.jooyeon.market.ingester.DbAuth.RateLimitedException rle) {
                    log.warn("DB 토큰 레이트리밋: index={}, retryAfterMs={}", i, rle.retryAfterMillis);
                } catch (Exception e) {
                    log.error("DB 토큰 사전 발급 실패: index={}", i, e);
                }
            }
            log.info("DB 토큰 사전 발급 완료");
        } catch (Exception e) {
            log.error("DB 토큰 사전 발급 작업 실패", e);
        }
    }
    
    /**
     * 매일 한국시간 01:00에 차트 데이터 수집 실행
     */
    @Scheduled(cron = "0 0 1 * * ?", zone = "Asia/Seoul")
    public void collectDailyChartData() {
        log.info("일일 차트 데이터 수집 시작: {}", LocalDateTime.now(ZoneId.of("Asia/Seoul")));
        
        try {
            // 병렬로 모든 차트 타입 처리
            List<CompletableFuture<Void>> futures = CHART_CONFIGS.stream()
                .map(config -> CompletableFuture.runAsync(() -> {
                    try {
                        collectChartDataForType(config);
                    } catch (Exception e) {
                        log.error("차트 데이터 수집 실패: type={}", config.type, e);
                    }
                }))
                .toList();
            
            // 모든 작업 완료 대기
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            
            log.info("일일 차트 데이터 수집 완료");
            
            // 집계 작업 수행 (1초 캔들만 안내)
            performAggregationTasks();
            
        } catch (Exception e) {
            log.error("일일 차트 데이터 수집 중 오류 발생", e);
        }
    }
    
    /**
     * 특정 차트 타입의 데이터 수집
     */
    private void collectChartDataForType(ChartConfig config) {
        log.info("차트 데이터 수집 시작: type={}, name={}", config.type, config.name);
        
        int successCount = 0;
        int errorCount = 0;
        
        for (String symbol : stockSymbols) {
            // 임시 제한: 삼성전자(005930)만 처리
            if (!"005930".equals(symbol)) {
                continue;
            }
            try {
                // 마지막 저장 시각 확인
                LocalDateTime lastSavedTime = hdfsStorage.getLastSavedTime(symbol, config.type);
                
                LocalDate fromDate;
                LocalDate toDate = LocalDate.now();
                
                if (lastSavedTime == null) {
                    // 첫 실행: 기본 기간만큼 과거 데이터 수집
                    fromDate = toDate.minus(config.defaultPeriod, config.unit);
                    log.info("첫 실행 - 전체 과거 데이터 수집: symbol={}, type={}, from={}", 
                        symbol, config.type, fromDate);
                } else {
                    // 증분 수집: 마지막 저장 시각 이후 데이터만
                    fromDate = lastSavedTime.toLocalDate();
                    log.debug("증분 데이터 수집: symbol={}, type={}, from={}", 
                        symbol, config.type, fromDate);
                }
                
                // 데이터 수집 및 저장
                collectAndSaveChartData(symbol, config, fromDate, toDate);
                
                // 마지막 저장 시각 업데이트
                hdfsStorage.saveLastSavedTime(symbol, config.type, LocalDateTime.now());
                
                successCount++;
                
                // API 호출 제한을 위한 딜레이
                Thread.sleep(100); // 100ms 딜레이
                
            } catch (Exception e) {
                log.error("종목별 차트 데이터 수집 실패: symbol={}, type={}", symbol, config.type, e);
                errorCount++;
            }
        }
        
        log.info("차트 데이터 수집 완료: type={}, 성공={}, 실패={}", 
            config.type, successCount, errorCount);
    }
    
    private void collectAndSaveChartData(String symbol, ChartConfig config, 
                                       LocalDate fromDate, LocalDate toDate) {
        
        ChartDataDto.ChartResponse response;
        
        // 차트 타입별 API 호출 (새로운 API 구조)
        switch (config.type) {
            case "Y" -> response = dbChartApiClient.getYearChart(symbol, fromDate, toDate, 500);
            case "M" -> response = dbChartApiClient.getMonthChart(symbol, fromDate, toDate, 500);
            case "W" -> response = dbChartApiClient.getWeekChart(symbol, fromDate, toDate, 1000);
            case "D" -> response = dbChartApiClient.getDayChart(symbol, fromDate, toDate, 2000);
            case "60m" -> response = dbChartApiClient.getMinuteChartPaged(symbol, 60, fromDate, toDate, 2000);
            case "30m" -> response = dbChartApiClient.getMinuteChartPaged(symbol, 30, fromDate, toDate, 2000);
            case "15m" -> response = dbChartApiClient.getMinuteChartPaged(symbol, 15, fromDate, toDate, 2000);
            case "5m" -> response = dbChartApiClient.getMinuteChartPaged(symbol, 5, fromDate, toDate, 2000);
            case "1m" -> response = dbChartApiClient.getMinuteChartPaged(symbol, 1, fromDate, toDate, 2000);
            case "1s" -> {
                // 1초 캔들: 틱 차트 API를 호출하여 틱 데이터를 1초 단위로 집계
                collectSecondCandlesFromTicks(symbol, fromDate, toDate);
                return;
            }
            default -> {
                log.warn("지원하지 않는 차트 타입: {}", config.type);
                return;
            }
        }
        
        // 응답 검증
        if (response == null || response.getOutput() == null || response.getOutput().isEmpty()) {
            log.warn("차트 데이터가 없음: symbol={}, type={}", symbol, config.type);
            return;
        }
        
        // 표준 캔들 데이터로 변환
        List<ChartDataDto.StandardCandle> candles = 
            chartDataProcessor.convertToStandardCandles(symbol, config.type, response);
        
        if (!candles.isEmpty()) {
            // HDFS에 저장
            hdfsStorage.saveChartData(symbol, config.type, candles);
            log.debug("차트 데이터 저장 완료: symbol={}, type={}, count={}", 
                symbol, config.type, candles.size());
        }
    }
    
    /**
     * 종목 코드 목록 로드 (kis.txt, db.txt 두 파일에서 로드)
     */
    private void loadStockSymbols() {
        try {
            List<String> allSymbols = new ArrayList<>();
            
            // KIS 종목 파일 읽기
            String kisFile = appProperties.kis().symbolsFile();
            try {
                List<String> kisSymbols = Files.readAllLines(Paths.get(kisFile))
                    .stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty() && !s.startsWith("#"))
                    .toList();
                allSymbols.addAll(kisSymbols);
                log.info("KIS 종목 코드 로드 완료: 파일={}, 종목 수={}", kisFile, kisSymbols.size());
            } catch (Exception e) {
                log.warn("KIS 종목 파일 로드 실패: {}", kisFile, e);
            }
            
            // DB 종목 파일 읽기
            String dbFile = appProperties.db().symbolsFile();
            try {
                List<String> dbSymbols = Files.readAllLines(Paths.get(dbFile))
                    .stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty() && !s.startsWith("#"))
                    .toList();
                allSymbols.addAll(dbSymbols);
                log.info("DB 종목 코드 로드 완료: 파일={}, 종목 수={}", dbFile, dbSymbols.size());
            } catch (Exception e) {
                log.warn("DB 종목 파일 로드 실패: {}", dbFile, e);
            }
            
            // 중복 제거 및 정렬
            stockSymbols = allSymbols.stream()
                .distinct()
                .sorted()
                .toList();
            
            log.info("전체 종목 코드 로드 완료: 총 종목 수={} (중복 제거 후)", stockSymbols.size());
            
            if (stockSymbols.isEmpty()) {
                log.error("로드된 종목이 없습니다. 파일을 확인해주세요: kis={}, db={}", 
                    appProperties.kis().symbolsFile(), appProperties.db().symbolsFile());
            }
            
        } catch (Exception e) {
            log.error("종목 코드 로드 실패", e);
            stockSymbols = List.of(); // 빈 리스트로 초기화
        }
    }
    
    /**
     * 차트 수집 완료 후 집계 작업 수행
     */
    private void performAggregationTasks() {
        log.info("집계 작업 시작");
        
        try {
            // 1. 틱 → 1초 캔들 집계 (실시간 처리로 전환)
            // generateSecondCandles(); // 틱 데이터는 HDFS에 저장하지 않고 실시간으로 1초 캔들 생성
            log.info("1초 캔들은 실시간 틱 스트림에서 생성됩니다.");

            log.info("모든 집계 작업 완료");
            
        } catch (Exception e) {
            log.error("집계 작업 중 오류 발생", e);
        }
    }
    
    /**
     * 틱 데이터를 1초 캔들로 집계
     */
    private void generateSecondCandles() {
        log.info("틱→1초 캔들 집계 시작");
        
        try {
            LocalDate today = LocalDate.now();
            LocalDate yesterday = today.minusDays(1);
            
            // 어제와 오늘의 틱 데이터를 1초 캔들로 집계 (병렬 처리)
            List<CompletableFuture<Void>> futures = stockSymbols.stream()
                .map(symbol -> CompletableFuture.runAsync(() -> {
                    try {
                        // 어제 틱 → 1초 캔들
                        tickToSecondAggregator.aggregateTickToSecondCandles(symbol, yesterday);
                        
                        // 오늘 틱 → 1초 캔들 (부분 데이터)
                        tickToSecondAggregator.aggregateTickToSecondCandles(symbol, today);
                        
                        log.debug("틱→1초 캔들 집계 완료: symbol={}", symbol);
                        
                        // 처리 제한을 위한 딜레이
                        Thread.sleep(50);
                        
                    } catch (Exception e) {
                        log.error("종목별 틱→1초 캔들 집계 실패: symbol={}", symbol, e);
                    }
                }))
                .toList();
            
            // 모든 1초 캔들 집계 작업 완료 대기
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            
            log.info("틱→1초 캔들 집계 완료: 처리 종목 수={}", stockSymbols.size());
            
        } catch (Exception e) {
            log.error("틱→1초 캔들 집계 중 오류 발생", e);
        }
    }
    
    /**
     * 연간 캔들 생성 (월차트 데이터 기반)
     */
    private void generateYearlyCandles() {
        // 사용 안함 (연간 캔들 미사용)
        log.info("연간 캔들 생성은 비활성화되었습니다.");
    }
    
    /**
     * 수동 차트 데이터 수집 (테스트용)
     */
    public void manualCollectChartData() {
        log.info("수동 차트 데이터 수집 시작");
        collectDailyChartData();
    }
    
    /**
     * 수동 연간 캔들 생성 (테스트용)
     */
    public void manualGenerateYearlyCandles() {
        log.info("수동 연간 캔들 생성은 비활성화되었습니다.");
    }
    
    /**
     * 수동 1초 캔들 생성 (테스트용)
     */
    public void manualGenerateSecondCandles() {
        log.info("수동 1초 캔들 생성 시작");
        generateSecondCandles();
    }
    
    /**
     * 특정 종목의 1초 캔들 생성 (특정 기간)
     */
    public void generateSecondCandlesForSymbol(String symbol, LocalDate fromDate, LocalDate toDate) {
        log.info("특정 종목 1초 캔들 생성: symbol={}, from={}, to={}", symbol, fromDate, toDate);
        try {
            tickToSecondAggregator.aggregateTickToSecondCandles(symbol, fromDate, toDate);
        } catch (Exception e) {
            log.error("특정 종목 1초 캔들 생성 실패: symbol={}", symbol, e);
        }
    }
    
    /**
     * 특정 종목의 전체 연간 캔들 생성 (초기화용)
     */
    public void generateAllYearlyCandlesForSymbol(String symbol) {
        log.info("특정 종목 연간 캔들 생성은 비활성화되었습니다: symbol={}", symbol);
    }
    
    /**
     * 틱 차트 데이터를 조회하여 1초 캔들로 집계 및 저장
     * 
     * 처리 과정:
     * 1. 날짜별로 틱 차트 API 호출 (하루씩 처리)
     * 2. 틱 데이터를 표준 캔들로 변환
     * 3. 1초 단위로 그룹화하여 집계
     * 4. 1초 캔들로 변환하여 HDFS에 저장
     */
    private void collectSecondCandlesFromTicks(String symbol, LocalDate fromDate, LocalDate toDate) {
        log.info("1초 캔들 수집 시작: symbol={}, from={}, to={}", symbol, fromDate, toDate);
        
        LocalDate currentDate = fromDate;
        int totalSecondCandles = 0;
        
        while (!currentDate.isAfter(toDate)) {
            try {
                // 1. 틱 차트 API 호출 (하루치, 최대 2000건)
                ChartDataDto.ChartResponse tickResponse = dbChartApiClient.getTickChart(symbol, currentDate, 2000);
                
                if (tickResponse == null || tickResponse.getOutput() == null || tickResponse.getOutput().isEmpty()) {
                    log.debug("틱 데이터가 없음: symbol={}, date={}", symbol, currentDate);
                    currentDate = currentDate.plusDays(1);
                    continue;
                }
                
                // 2. 틱 데이터를 표준 캔들로 변환
                List<ChartDataDto.StandardCandle> tickCandles = 
                    chartDataProcessor.convertToStandardCandles(symbol, "T", tickResponse);
                
                if (tickCandles.isEmpty()) {
                    log.debug("변환된 틱 데이터가 없음: symbol={}, date={}", symbol, currentDate);
                    currentDate = currentDate.plusDays(1);
                    continue;
                }
                
                // 3. 1초 단위로 그룹화
                Map<LocalDateTime, List<ChartDataDto.StandardCandle>> secondGroups = 
                    tickCandles.stream()
                        .collect(Collectors.groupingBy(
                            tick -> tick.getTimestamp().withNano(0), // 초 단위로 절삭
                            TreeMap::new, // 시간순 정렬
                            Collectors.toList()
                        ));
                
                // 4. 1초 캔들로 집계
                List<ChartDataDto.StandardCandle> secondCandles = new ArrayList<>();
                
                for (Map.Entry<LocalDateTime, List<ChartDataDto.StandardCandle>> entry : secondGroups.entrySet()) {
                    LocalDateTime secondTimestamp = entry.getKey();
                    List<ChartDataDto.StandardCandle> ticksInSecond = entry.getValue();
                    
                    // 시간순 정렬
                    ticksInSecond.sort(Comparator.comparing(ChartDataDto.StandardCandle::getTimestamp));
                    
                    if (ticksInSecond.isEmpty()) {
                        continue;
                    }
                    
                    ChartDataDto.StandardCandle firstTick = ticksInSecond.get(0);
                    ChartDataDto.StandardCandle lastTick = ticksInSecond.get(ticksInSecond.size() - 1);
                    
                    // 1초 캔들 생성
                    ChartDataDto.StandardCandle secondCandle = new ChartDataDto.StandardCandle();
                    secondCandle.setSymbol(symbol);
                    secondCandle.setChartType("1s");
                    secondCandle.setTimestamp(secondTimestamp);
                    secondCandle.setCreatedAt(LocalDateTime.now());
                    
                    // OHLC 계산
                    secondCandle.setOpen(firstTick.getClose());    // 해당 초 첫 틱의 가격
                    secondCandle.setClose(lastTick.getClose());    // 해당 초 마지막 틱의 가격
                    
                    // 해당 초 내 최고가/최저가 계산
                    long secondHigh = ticksInSecond.stream()
                        .mapToLong(ChartDataDto.StandardCandle::getClose)
                        .max().orElse(0L);
                    long secondLow = ticksInSecond.stream()
                        .mapToLong(ChartDataDto.StandardCandle::getClose)
                        .min().orElse(0L);
                    
                    secondCandle.setHigh(secondHigh);
                    secondCandle.setLow(secondLow);
                    
                    // 해당 초 내 거래량/거래대금 합계
                    long totalVolume = ticksInSecond.stream()
                        .mapToLong(ChartDataDto.StandardCandle::getVolume)
                        .sum();
                    long totalValue = ticksInSecond.stream()
                        .mapToLong(ChartDataDto.StandardCandle::getValue)
                        .sum();
                    
                    secondCandle.setVolume(totalVolume);
                    secondCandle.setValue(totalValue);
                    secondCandle.setIsFinal(true);
                    secondCandle.setWm(0L);
                    
                    secondCandles.add(secondCandle);
                }
                
                // 5. 시간 순서대로 정렬 후 HDFS에 저장
                if (!secondCandles.isEmpty()) {
                    // 시간 순서대로 정렬 (과거 → 현재)
                    secondCandles.sort(Comparator.comparing(ChartDataDto.StandardCandle::getTimestamp));
                    hdfsStorage.saveChartData(symbol, "1s", secondCandles);
                    totalSecondCandles += secondCandles.size();
                    log.info("1초 캔들 저장 완료: symbol={}, date={}, count={}", 
                        symbol, currentDate, secondCandles.size());
                }
                
                // API 호출 제한을 위한 딜레이
                Thread.sleep(250); // 틱 차트 API도 4 TPS 제한
                
            } catch (Exception e) {
                log.error("1초 캔들 수집 실패: symbol={}, date={}", symbol, currentDate, e);
            }
            
            currentDate = currentDate.plusDays(1);
        }
        
        log.info("1초 캔들 수집 완료: symbol={}, from={}, to={}, totalCount={}", 
            symbol, fromDate, toDate, totalSecondCandles);
    }
}
