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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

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
     */
    public void saveChartData(String symbol, String chartType, List<ChartDataDto.StandardCandle> candles) {
        try {
            // 저장 경로: /lake/candles.krw/charts/{chartType}/{yyyy}/{MM}/{dd}/{HH}/{symbol}.jsonl
            LocalDateTime now = LocalDateTime.now();
            String year = String.valueOf(now.getYear());
            String month = String.format("%02d", now.getMonthValue());
            String day = String.format("%02d", now.getDayOfMonth());
            String hour = String.format("%02d", now.getHour());
            
            String hdfsPath = String.format("%s/charts/%s/%s/%s/%s/%s/%s.jsonl", 
                candleProps.hdfs.root, chartType, year, month, day, hour, symbol);
            
            Path path = new Path(hdfsPath);
            
            // 디렉토리 생성
            Path parentDir = path.getParent();
            if (!hdfs.exists(parentDir)) {
                hdfs.mkdirs(parentDir);
                log.info("HDFS 디렉토리 생성: {}", parentDir);
            }
            
            // JSON Lines 형태로 저장
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(hdfs.create(path, true)))) {
                
                for (ChartDataDto.StandardCandle candle : candles) {
                    String json = objectMapper.writeValueAsString(candle);
                    writer.write(json);
                    writer.newLine();
                }
                
                log.info("차트 데이터 HDFS 저장 완료: path={}, count={}", hdfsPath, candles.size());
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
     */
    public boolean existsChartData(String symbol, String chartType, LocalDate date) {
        try {
            // 시간별 분산 저장된 파일들 중 해당 날짜의 파일이 있는지 확인
            String year = String.valueOf(date.getYear());
            String month = String.format("%02d", date.getMonthValue());
            String day = String.format("%02d", date.getDayOfMonth());
            
            // 해당 날짜의 모든 시간대 파일 확인
            for (int hour = 0; hour < 24; hour++) {
                String hourStr = String.format("%02d", hour);
                String hdfsPath = String.format("%s/charts/%s/%s/%s/%s/%s/%s.jsonl", 
                    candleProps.hdfs.root, chartType, year, month, day, hourStr, symbol);
                
                Path path = new Path(hdfsPath);
                if (hdfs.exists(path)) {
                    return true;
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
     * 특정 기간의 차트 데이터 조회 (시간별 분산 저장 고려)
     */
    public List<ChartDataDto.StandardCandle> getChartData(String symbol, String chartType, 
                                                         LocalDate fromDate, LocalDate toDate) {
        List<ChartDataDto.StandardCandle> allCandles = new ArrayList<>();
        
        try {
            LocalDate currentDate = fromDate;
            while (!currentDate.isAfter(toDate)) {
                String year = String.valueOf(currentDate.getYear());
                String month = String.format("%02d", currentDate.getMonthValue());
                String day = String.format("%02d", currentDate.getDayOfMonth());
                
                // 해당 날짜의 모든 시간대 파일 조회
                for (int hour = 0; hour < 24; hour++) {
                    String hourStr = String.format("%02d", hour);
                    String hdfsPath = String.format("%s/charts/%s/%s/%s/%s/%s/%s.jsonl", 
                        candleProps.hdfs.root, chartType, year, month, day, hourStr, symbol);
                    
                    Path path = new Path(hdfsPath);
                    if (hdfs.exists(path)) {
                        List<ChartDataDto.StandardCandle> dayCandles = readChartDataFromFile(path);
                        allCandles.addAll(dayCandles);
                    }
                }
                
                currentDate = currentDate.plusDays(1);
            }
            
            // 시간순으로 정렬
            allCandles.sort((c1, c2) -> c1.getTimestamp().compareTo(c2.getTimestamp()));
            
            log.info("차트 데이터 조회 완료: symbol={}, chartType={}, from={}, to={}, count={}", 
                symbol, chartType, fromDate, toDate, allCandles.size());
            
            return allCandles;
            
        } catch (Exception e) {
            log.error("차트 데이터 조회 실패: symbol={}, chartType={}, from={}, to={}", 
                symbol, chartType, fromDate, toDate, e);
            throw new RuntimeException("차트 데이터 조회 실패", e);
        }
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
                    candles.add(candle);
                }
            }
            
        } catch (Exception e) {
            log.error("파일에서 차트 데이터 읽기 실패: path={}", path, e);
        }
        
        return candles;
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
