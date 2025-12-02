package com.jooyeon.market.chart.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jooyeon.market.candle.config.CandleProps;
import com.jooyeon.market.chart.dto.ChartDataDto;
import lombok.extern.slf4j.Slf4j;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.Path;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 차트 데이터 HDFS 저장 서비스
 */
@Slf4j
@Service
public class ChartDataHdfsStorage {
    
    private final FileSystem hdfs;
    private final ObjectMapper objectMapper;
    private final CandleProps candleProps;
    
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    
    public ChartDataHdfsStorage(CandleProps candleProps) throws Exception {
        this.candleProps = candleProps;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        
        // HDFS 설정
        Configuration conf = new Configuration();
        conf.set("fs.defaultFS", candleProps.hdfs.uri);
        // Hadoop 클라이언트 보안 비활성화
        conf.set("hadoop.security.authentication", "simple");
        conf.set("hadoop.security.authorization", "false");
        
        this.hdfs = FileSystem.get(conf);
        log.info("HDFS 연결 성공: {}", candleProps.hdfs.uri);
    }
    
    /**
     * 차트 데이터 HDFS 저장
     * 최적화: 차트 타입별로 파티션 단위를 다르게 가져가 저장 공간/조회 성능 개선
     * 경로 구조:
     *   - 일(D) / 주(W): /charts/{chartType}/{symbol}/{yyyy}/{MM}/{dd}/part-*.jsonl
     *   - 월(M):         /charts/{chartType}/{symbol}/{yyyy}/{MM}/part-*.jsonl
     *   - 년(Y):         /charts/{chartType}/{symbol}/{yyyy}/part-*.jsonl
     *   - 분/초:         /charts/{chartType}/{symbol}/{yyyy}/{MM}/{dd}/{HH}/part-*.jsonl
     */
    public void saveChartData(String symbol, String chartType, List<ChartDataDto.StandardCandle> candles) {
        try {
            // 저장 전에 시간 순서대로 정렬 (과거 → 현재)
            candles.sort((c1, c2) -> c1.getTimestamp().compareTo(c2.getTimestamp()));
            
            boolean isDateOnly = isDateOnlyChartType(chartType);

            // 그룹핑: 
            //  - D/W: yyyy/MM/dd
            //  - M  : yyyy/MM
            //  - Y  : yyyy
            //  - 분/초: yyyy/MM/dd/HH
            Map<String, List<ChartDataDto.StandardCandle>> partitionToCandles = new java.util.HashMap<>();
            for (ChartDataDto.StandardCandle candle : candles) {
                LocalDateTime ts = candle.getTimestamp();
                String year = String.valueOf(ts.getYear());
                String month = String.format("%02d", ts.getMonthValue());
                String day = String.format("%02d", ts.getDayOfMonth());

                String key;
                if (!isDateOnly) {
                    // 분/초 차트: 시간 파티션 포함
                    String hour = String.format("%02d", ts.getHour());
                    key = String.join("/", year, month, day, hour);
                } else if ("M".equals(chartType)) {
                    // 월차트: 월 단위만 파티션
                    key = String.join("/", year, month);
                } else if ("Y".equals(chartType)) {
                    // 연차트: 연 단위만 파티션
                    key = year;
                } else {
                    // D/W: 일 단위 파티션
                    key = String.join("/", year, month, day);
                }
                partitionToCandles.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(candle);
            }

            int total = 0;
            for (Map.Entry<String, List<ChartDataDto.StandardCandle>> entry : partitionToCandles.entrySet()) {
                String partitionKey = entry.getKey();
                List<ChartDataDto.StandardCandle> group = entry.getValue();

                // 각 파티션 내에서도 시간 순서대로 정렬 (과거 → 현재)
                group.sort((c1, c2) -> c1.getTimestamp().compareTo(c2.getTimestamp()));
                
                // 년/월 차트의 경우 같은 파티션 내 중복 제거 (가장 최신 데이터만 유지)
                if ("Y".equals(chartType) || "M".equals(chartType)) {
                    if (group.size() > 1) {
                        // 같은 년도/월에 여러 캔들이 있으면 가장 최신 것만 유지
                        ChartDataDto.StandardCandle latest = group.get(group.size() - 1);
                        group.clear();
                        group.add(latest);
                        log.debug("년/월 차트 중복 제거: chartType={}, partition={}, 최신 캔들만 유지", 
                            chartType, partitionKey);
                    }
                } else if ("1s".equals(chartType)) {
                    // 1초 캔들: 같은 타임스탬프를 가진 캔들 중복 제거 (가장 최신 데이터만 유지)
                    int originalSize = group.size();
                    Map<LocalDateTime, ChartDataDto.StandardCandle> uniqueCandles = new java.util.LinkedHashMap<>();
                    for (ChartDataDto.StandardCandle candle : group) {
                        LocalDateTime key = candle.getTimestamp();
                        // 같은 타임스탬프가 이미 있으면, createdAt이 더 최신인 것으로 교체
                        if (!uniqueCandles.containsKey(key) || 
                            candle.getCreatedAt().isAfter(uniqueCandles.get(key).getCreatedAt())) {
                            uniqueCandles.put(key, candle);
                        }
                    }
                    group.clear();
                    group.addAll(uniqueCandles.values());
                    group.sort((c1, c2) -> c1.getTimestamp().compareTo(c2.getTimestamp()));
                    if (originalSize > uniqueCandles.size()) {
                        log.debug("1초 캔들 중복 제거: chartType={}, partition={}, 원본={}, 제거 후={}", 
                            chartType, partitionKey, originalSize, uniqueCandles.size());
                    }
                }

                // 디렉토리 경로 구성
                String dirPath = String.format("%s/charts/%s/%s/%s/",
                        candleProps.hdfs.root, chartType, symbol, partitionKey);
                Path dir = new Path(dirPath);

                if (!hdfs.exists(dir)) {
                    hdfs.mkdirs(dir);
                    log.info("HDFS 디렉토리 생성: {}", dir);
                } else {
                    // 기존 파일 삭제 (같은 파티션의 기존 캔들 제거)
                    log.debug("기존 파티션 디렉토리 존재, 기존 파일 삭제 시작: chartType={}, symbol={}, partition={}", 
                        chartType, symbol, partitionKey);
                    deleteExistingFilesInPartition(dir);
                }

                // Flink sink 스타일 part 파일명
                String fileName = String.format("part-%d-%s.jsonl",
                        System.currentTimeMillis(), java.util.UUID.randomUUID().toString().substring(0, 8));
                Path path = new Path(dir, fileName);

                // JSON Lines 형태로 저장 (새 파일 생성)
                try (BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(hdfs.create(path, false)), 256 * 1024)) {
                    for (ChartDataDto.StandardCandle c : group) {
                        long windowStart = c.getTimestamp().atZone(java.time.ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli();
                        // Flink Candle 스키마에 맞춰 저장
                        java.util.Map<String, Object> line = new java.util.LinkedHashMap<>();
                        line.put("symbol", c.getSymbol());
                        line.put("timeframe", chartType);
                        line.put("windowStart", windowStart);
                        line.put("windowEnd", windowStart); // 고정(조회 시 서버가 windowMs 계산)
                        line.put("open", c.getOpen());
                        line.put("high", c.getHigh());
                        line.put("low", c.getLow());
                        line.put("close", c.getClose());
                        line.put("volume", c.getVolume());
                        line.put("isFinal", true);
                        line.put("wm", windowStart);
                        writer.write(objectMapper.writeValueAsString(line));
                        writer.newLine();
                    }
                }

                total += group.size();
                log.info("차트 데이터 HDFS 저장 완료: dir={}, file={}, count={}", dirPath, fileName, group.size());
            }

            if (partitionToCandles.isEmpty()) {
                log.warn("차트 데이터가 없어 저장할 파티션이 없습니다: symbol={}, chartType={}", symbol, chartType);
            } else {
                log.info("차트 데이터 HDFS 저장 총계: symbol={}, chartType={}, totalCount={}, partitions={}, dateOnly={}",
                        symbol, chartType, total, partitionToCandles.size(), isDateOnly);
            }

        } catch (Exception e) {
            log.error("차트 데이터 HDFS 저장 실패: symbol={}, chartType={}", symbol, chartType, e);
            throw new RuntimeException("HDFS 저장 실패", e);
        }
    }
    
    /**
     * 마지막 저장 시각 조회
     */
    public LocalDateTime getLastSavedTime(String symbol, String chartType) {
        try {
            // 타임스탬프 파일 경로: /lake/candles.krw/charts/timestamps/{chartType}/{symbol}.txt
            String timestampPath = String.format("%s/charts/timestamps/%s/%s.txt", 
                candleProps.hdfs.root, chartType, symbol);
            
            Path path = new Path(timestampPath);
            
            if (!hdfs.exists(path)) {
                log.info("타임스탬프 파일이 없음, 첫 실행으로 간주: {}", timestampPath);
                return null; // 첫 실행
            }
            
            // 파일에서 타임스탬프 읽기
            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(hdfs.open(path)))) {
                
                String timestampStr = reader.readLine();
                if (timestampStr != null && !timestampStr.trim().isEmpty()) {
                    return LocalDateTime.parse(timestampStr.trim(), DATETIME_FORMAT);
                }
            }
            
            return null;
            
        } catch (Exception e) {
            log.error("마지막 저장 시각 조회 실패: symbol={}, chartType={}", symbol, chartType, e);
            return null;
        }
    }
    
    /**
     * 마지막 저장 시각 기록
     */
    public void saveLastSavedTime(String symbol, String chartType, LocalDateTime timestamp) {
        try {
            // 타임스탬프 파일 경로: /lake/candles.krw/charts/timestamps/{chartType}/{symbol}.txt
            String timestampPath = String.format("%s/charts/timestamps/%s/%s.txt", 
                candleProps.hdfs.root, chartType, symbol);
            
            Path path = new Path(timestampPath);
            
            // 디렉토리 생성
            Path parentDir = path.getParent();
            if (!hdfs.exists(parentDir)) {
                hdfs.mkdirs(parentDir);
            }
            
            // 타임스탬프 저장
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(hdfs.create(path, true)))) {
                
                writer.write(timestamp.format(DATETIME_FORMAT));
                
                log.info("마지막 저장 시각 기록: symbol={}, chartType={}, timestamp={}", 
                    symbol, chartType, timestamp.format(DATETIME_FORMAT));
            }
            
        } catch (Exception e) {
            log.error("마지막 저장 시각 기록 실패: symbol={}, chartType={}", symbol, chartType, e);
            throw new RuntimeException("타임스탬프 저장 실패", e);
        }
    }
    
    /**
     * 특정 기간의 차트 데이터 존재 여부 확인
     * 최적화: 차트 타입별 파티션 단위에 맞춰 최소 디렉토리만 확인
     *   - D/W: 일 단위 디렉토리
     *   - M  : 월 단위 디렉토리
     *   - Y  : 연 단위 디렉토리
     *   - 분/초: 시간 단위 디렉토리
     */
    public boolean existsChartData(String symbol, String chartType, LocalDate date) {
        try {
            String year = String.valueOf(date.getYear());
            String month = String.format("%02d", date.getMonthValue());
            String day = String.format("%02d", date.getDayOfMonth());
            
            boolean isDateOnly = isDateOnlyChartType(chartType);

            if (!isDateOnly) {
                // 분/초 차트: 모든 시간대 확인 (기존 방식 유지)
            for (int hour = 0; hour < 24; hour++) {
                String hourStr = String.format("%02d", hour);
                    String dirPath = String.format("%s/charts/%s/%s/%s/%s/%s/%s/",
                        candleProps.hdfs.root, chartType, symbol, year, month, day, hourStr);
                    Path dir = new Path(dirPath);
                    if (hdfs.exists(dir)) {
                        org.apache.hadoop.fs.FileStatus[] files = hdfs.listStatus(dir);
                        if (files != null && files.length > 0) {
                    return true;
                        }
                    }
                }
            } else if ("M".equals(chartType)) {
                // 월차트: 월 디렉토리만 확인
                String dirPath = String.format("%s/charts/%s/%s/%s/%s/",
                    candleProps.hdfs.root, chartType, symbol, year, month);
                Path dir = new Path(dirPath);
                if (hdfs.exists(dir)) {
                    org.apache.hadoop.fs.FileStatus[] files = hdfs.listStatus(dir);
                    return files != null && files.length > 0;
                }
            } else if ("Y".equals(chartType)) {
                // 연차트: 연 디렉토리만 확인
                String dirPath = String.format("%s/charts/%s/%s/%s/",
                    candleProps.hdfs.root, chartType, symbol, year);
                Path dir = new Path(dirPath);
                if (hdfs.exists(dir)) {
                    org.apache.hadoop.fs.FileStatus[] files = hdfs.listStatus(dir);
                    return files != null && files.length > 0;
                }
            } else {
                // D/W: 일 단위 디렉토리 확인
                String dirPath = String.format("%s/charts/%s/%s/%s/%s/%s/",
                    candleProps.hdfs.root, chartType, symbol, year, month, day);
                Path dir = new Path(dirPath);
                if (hdfs.exists(dir)) {
                    org.apache.hadoop.fs.FileStatus[] files = hdfs.listStatus(dir);
                    return files != null && files.length > 0;
                }
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("차트 데이터 존재 여부 확인 실패: symbol={}, chartType={}, date={}", 
                symbol, chartType, date, e);
            return false;
        }
    }
    
    /**
     * 일/주/월/년 차트인지 확인
     */
    private boolean isDateOnlyChartType(String chartType) {
        return "D".equals(chartType) || "W".equals(chartType) || "M".equals(chartType) || "Y".equals(chartType);
    }
    
    /**
     * 특정 기간의 차트 데이터 조회 (시간별 분산 저장 고려)
     * 최적화: 
     *   - D/W: 일 단위 디렉토리에서 조회
     *   - M  : 월 단위 디렉토리에서 조회 (월별 1번만 스캔)
     *   - Y  : 연 단위 디렉토리에서 조회 (연별 1번만 스캔)
     *   - 분/초: 기존과 동일하게 시간별 디렉토리 조회
     */
    public List<ChartDataDto.StandardCandle> getChartData(String symbol, String chartType, 
                                                         LocalDate fromDate, LocalDate toDate) {
        List<ChartDataDto.StandardCandle> allCandles = new ArrayList<>();
        
        try {
            boolean isDateOnly = isDateOnlyChartType(chartType);
            
            LocalDate currentDate = fromDate;
            // 월/년 차트에서 중복 디렉토리 조회를 피하기 위한 방문 체크
            java.util.Set<String> visitedMonths = new java.util.HashSet<>();
            java.util.Set<String> visitedYears = new java.util.HashSet<>();

            while (!currentDate.isAfter(toDate)) {
                String year = String.valueOf(currentDate.getYear());
                String month = String.format("%02d", currentDate.getMonthValue());
                String day = String.format("%02d", currentDate.getDayOfMonth());
                
                if (!isDateOnly) {
                    // 분/초 차트: 모든 시간대 디렉토리 조회
                for (int hour = 0; hour < 24; hour++) {
                    String hourStr = String.format("%02d", hour);
                    String dirPath = String.format("%s/charts/%s/%s/%s/%s/%s/%s/", 
                        candleProps.hdfs.root, chartType, symbol, year, month, day, hourStr);
                    Path dir = new Path(dirPath);
                    if (hdfs.exists(dir)) {
                            readFilesFromDirectory(dir, allCandles, chartType, true);
                        }
                    }
                } else if ("M".equals(chartType)) {
                    // 월차트: 월 디렉토리에서만 조회 (같은 월은 한 번만 스캔)
                    String monthKey = String.join("/", year, month);
                    if (!visitedMonths.contains(monthKey)) {
                        visitedMonths.add(monthKey);
                        String dirPath = String.format("%s/charts/%s/%s/%s/", 
                            candleProps.hdfs.root, chartType, symbol, monthKey);
                        Path dir = new Path(dirPath);
                        if (hdfs.exists(dir)) {
                            readFilesFromDirectory(dir, allCandles, chartType, false);
                        }
                    }
                } else if ("Y".equals(chartType)) {
                    // 연차트: 연 디렉토리에서만 조회 (같은 해는 한 번만 스캔)
                    if (!visitedYears.contains(year)) {
                        visitedYears.add(year);
                        String dirPath = String.format("%s/charts/%s/%s/%s/", 
                            candleProps.hdfs.root, chartType, symbol, year);
                        Path dir = new Path(dirPath);
                        if (hdfs.exists(dir)) {
                            readFilesFromDirectory(dir, allCandles, chartType, false);
                        }
                    }
                } else {
                    // D/W: 일 단위 디렉토리에서 조회
                    String dirPath = String.format("%s/charts/%s/%s/%s/%s/%s/",
                        candleProps.hdfs.root, chartType, symbol, year, month, day);
                    Path dir = new Path(dirPath);
                    if (hdfs.exists(dir)) {
                        readFilesFromDirectory(dir, allCandles, chartType, false);
                    }
                }
                
                currentDate = currentDate.plusDays(1);
            }
            
            // 시간순으로 정렬
            allCandles.sort((c1, c2) -> c1.getTimestamp().compareTo(c2.getTimestamp()));
            
            log.info("차트 데이터 조회 완료: symbol={}, chartType={}, from={}, to={}, count={}, dateOnly={}", 
                symbol, chartType, fromDate, toDate, allCandles.size(), isDateOnly);
            
            return allCandles;
            
        } catch (Exception e) {
            log.error("차트 데이터 조회 실패: symbol={}, chartType={}, from={}, to={}", 
                symbol, chartType, fromDate, toDate, e);
            throw new RuntimeException("차트 데이터 조회 실패", e);
        }
    }
    
    /**
     * 디렉토리에서 파일들을 읽어서 캔들 데이터 수집
     */
    private void readFilesFromDirectory(Path dir, List<ChartDataDto.StandardCandle> allCandles, 
                                      String chartType, boolean includeFlinkData) {
        try {
                        org.apache.hadoop.fs.FileStatus[] files = hdfs.listStatus(dir);
                        if (files != null) {
                            // @chart/ 서비스 파일들 (.jsonl)
                            List<ChartDataDto.StandardCandle> chartServiceCandles = new ArrayList<>();
                            // @flink-candle-job/ 서비스 파일들 (Flink Sink)
                            List<ChartDataDto.StandardCandle> flinkCandles = new ArrayList<>();
                            
                            for (org.apache.hadoop.fs.FileStatus f : files) {
                                if (!f.isDirectory() && f.getPath().getName().startsWith("part-")) {
                                    String fileName = f.getPath().getName();
                                    
                                    if (fileName.endsWith(".jsonl")) {
                                        // @chart/ 서비스 파일 (.jsonl)
                                        List<ChartDataDto.StandardCandle> dayCandles = readChartDataFromFile(f.getPath());
                                        chartServiceCandles.addAll(dayCandles);
                        } else if (includeFlinkData && fileName.contains(".inprogress.")) {
                            // @flink-candle-job/ 서비스 파일 (Flink Sink) - 분/초 차트만
                                        List<ChartDataDto.StandardCandle> dayCandles = readChartDataFromFile(f.getPath());
                                        flinkCandles.addAll(dayCandles);
                                    }
                                }
                            }
                            
                            // @chart/ 서비스 데이터 추가 (과거 데이터)
                            allCandles.addAll(chartServiceCandles);
                            
                            // @flink-candle-job/ 서비스 데이터 필터링 (실시간 데이터)
                if (includeFlinkData && !flinkCandles.isEmpty()) {
                                List<ChartDataDto.StandardCandle> filteredFlinkCandles = filterFlinkCandles(flinkCandles, chartType);
                                allCandles.addAll(filteredFlinkCandles);
                            }
                        }
        } catch (Exception e) {
            log.error("디렉토리에서 파일 읽기 실패: dir={}", dir, e);
        }
    }
    
    /**
     * Flink 캔들 데이터 필터링 (windowEnd가 분 차트 간격의 마지막 것만 선택)
     */
    private List<ChartDataDto.StandardCandle> filterFlinkCandles(List<ChartDataDto.StandardCandle> flinkCandles, String chartType) {
        if (flinkCandles.isEmpty()) {
            return flinkCandles;
        }
        
        // 분 차트 간격 계산 (밀리초)
        long intervalMs = getIntervalMs(chartType);
        
        // windowEnd 기준으로 그룹화하여 각 간격의 마지막 캔들만 선택
        Map<Long, ChartDataDto.StandardCandle> latestCandles = new HashMap<>();
        
        for (ChartDataDto.StandardCandle candle : flinkCandles) {
            if (candle.getWindowEnd() != null) {
                // windowEnd를 간격으로 나누어 그룹 키 생성
                long groupKey = candle.getWindowEnd() / intervalMs;
                
                // 같은 그룹의 캔들 중 windowEnd가 가장 큰 것만 선택
                ChartDataDto.StandardCandle existing = latestCandles.get(groupKey);
                if (existing == null || candle.getWindowEnd() > existing.getWindowEnd()) {
                    latestCandles.put(groupKey, candle);
                }
            }
        }
        
        return new ArrayList<>(latestCandles.values());
    }
    
    /**
     * 차트 타입별 간격 계산 (밀리초)
     */
    private long getIntervalMs(String chartType) {
        return switch (chartType) {
            case "1m" -> 60_000L;           // 1분
            case "5m" -> 5 * 60_000L;      // 5분
            case "15m" -> 15 * 60_000L;    // 15분
            case "30m" -> 30 * 60_000L;    // 30분
            case "60m" -> 60 * 60_000L;    // 1시간
            case "1s" -> 1_000L;            // 1초
            case "D" -> 24 * 60 * 60_000L; // 1일
            case "W" -> 7 * 24 * 60 * 60_000L; // 1주
            case "M" -> 30L * 24 * 60 * 60_000L; // 1개월
            case "Y" -> 365L * 24 * 60 * 60_000L; // 1년
            default -> 60_000L; // 기본 1분
        };
    }
    
    /**
     * 단일 파일에서 차트 데이터 읽기
     */
    private List<ChartDataDto.StandardCandle> readChartDataFromFile(Path path) {
        List<ChartDataDto.StandardCandle> candles = new ArrayList<>();
        
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(hdfs.open(path)))) {
            
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    ChartDataDto.StandardCandle candle = objectMapper.readValue(line, ChartDataDto.StandardCandle.class);
                    
                    // windowStart에서 timestamp 생성
                    if (candle.getWindowStart() != null && candle.getTimestamp() == null) {
                        LocalDateTime timestamp = LocalDateTime.ofInstant(
                            Instant.ofEpochMilli(candle.getWindowStart()),
                            ZoneId.of("Asia/Seoul")
                        );
                        candle.setTimestamp(timestamp);
                    }
                    
                    candles.add(candle);
                }
            }
            
        } catch (Exception e) {
            log.error("파일에서 차트 데이터 읽기 실패: path={}", path, e);
        }
        
        return candles;
    }
    
    /**
     * 파티션 디렉토리의 기존 파일들 삭제
     * 같은 일/월/년 파티션에 저장된 기존 캔들 파일을 삭제하여 중복 방지
     */
    private void deleteExistingFilesInPartition(Path dir) {
        try {
            log.debug("파티션 디렉토리 확인: {}", dir);
            org.apache.hadoop.fs.FileStatus[] files = hdfs.listStatus(dir);
            
            if (files == null) {
                log.debug("파티션 디렉토리가 비어있음: {}", dir);
                return;
            }
            
            log.debug("파티션 디렉토리 파일 수: {}, dir={}", files.length, dir);
            
            int deletedCount = 0;
            for (org.apache.hadoop.fs.FileStatus file : files) {
                String fileName = file.getPath().getName();
                log.debug("파일 확인: name={}, isDirectory={}, dir={}", fileName, file.isDirectory(), dir);
                
                if (!file.isDirectory() && fileName.startsWith("part-")) {
                    boolean deleted = hdfs.delete(file.getPath(), false);
                    if (deleted) {
                        deletedCount++;
                        log.info("기존 파일 삭제 성공: {}", file.getPath());
                    } else {
                        log.warn("기존 파일 삭제 실패 (파일이 없거나 삭제 실패): {}", file.getPath());
                    }
                }
            }
            
            if (deletedCount > 0) {
                log.info("파티션 기존 파일 삭제 완료: dir={}, deletedCount={}", dir, deletedCount);
            } else {
                log.debug("삭제할 기존 파일이 없음: dir={}", dir);
            }
        } catch (Exception e) {
            log.error("파티션 기존 파일 삭제 실패: dir={}", dir, e);
            // 삭제 실패해도 계속 진행 (새 파일은 저장됨)
        }
    }
    
    /**
     * HDFS 연결 종료
     */
    public void close() {
        try {
            if (hdfs != null) {
                hdfs.close();
            }
        } catch (Exception e) {
            log.error("HDFS 연결 종료 실패", e);
        }
    }
}
