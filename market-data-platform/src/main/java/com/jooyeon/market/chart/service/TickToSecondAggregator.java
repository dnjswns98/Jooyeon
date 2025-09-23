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
import java.util.*;
import java.util.stream.Collectors;

/**
 * 틱 데이터를 1초 캔들로 집계하는 서비스
 */
@Slf4j
@Service
public class TickToSecondAggregator {
    
    private final FileSystem hdfs;
    private final ObjectMapper objectMapper;
    private final CandleProps candleProps;
    
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String TICK_CHART_TYPE = "T";  // 실시간 틱 데이터 (HDFS 저장 안함)
    private static final String SECOND_CHART_TYPE = "1s";
    
    public TickToSecondAggregator(CandleProps candleProps) throws Exception {
        this.candleProps = candleProps;
        this.objectMapper = new ObjectMapper();
        
        // HDFS 설정
        Configuration conf = new Configuration();
        conf.set("fs.defaultFS", candleProps.hdfs.uri);
        conf.set("hadoop.security.authentication", "simple");
        conf.set("hadoop.security.authorization", "false");
        
        this.hdfs = FileSystem.get(conf);
        log.info("틱→1초 집계기 HDFS 연결 성공: {}", candleProps.hdfs.uri);
    }
    
    /**
     * 특정 종목의 틱 데이터를 1초 캔들로 집계
     * 
     * 주의: 틱 데이터는 더이상 HDFS에 저장하지 않고 실시간으로 1초 캔들로 집계됩니다.
     * 이 메소드는 과거 데이터 처리용으로 남겨두지만, 실제로는 실시간 스트림에서 처리해야 합니다.
     */
    public void aggregateTickToSecondCandles(String symbol, LocalDate date) {
        try {
            log.info("틱→1초 캔들 집계 시작: symbol={}, date={} (실시간 처리 권장)", symbol, date);
            
            // 틱 데이터는 HDFS에 저장되지 않으므로 실시간 스트림에서 처리
            log.warn("틱 데이터는 HDFS에 저장되지 않습니다. 실시간 스트림에서 1초 캔들로 집계하세요: symbol={}, date={}", symbol, date);
            return;
            
            /*
            // 과거 로직 (틱 HDFS 저장 시)
            List<ChartDataDto.StandardCandle> tickData = loadTickData(symbol, date);
            
            if (tickData.isEmpty()) {
                log.warn("틱 데이터가 없어 1초 캔들 집계 불가: symbol={}, date={}", symbol, date);
                return;
            }
            
            // 1초 단위로 그룹화하여 집계
            Map<LocalDateTime, List<ChartDataDto.StandardCandle>> secondGroups = groupTicksBySecond(tickData);
            
            List<ChartDataDto.StandardCandle> secondCandles = new ArrayList<>();
            
            for (Map.Entry<LocalDateTime, List<ChartDataDto.StandardCandle>> entry : secondGroups.entrySet()) {
                LocalDateTime secondTimestamp = entry.getKey();
                List<ChartDataDto.StandardCandle> secondTicks = entry.getValue();
                
                // 해당 초의 틱 데이터를 1초 캔들로 집계
                ChartDataDto.StandardCandle secondCandle = aggregateToSecondCandle(symbol, secondTimestamp, secondTicks);
                if (secondCandle != null) {
                    secondCandles.add(secondCandle);
                }
            }
            
            // 1초 캔들 데이터 저장
            if (!secondCandles.isEmpty()) {
                saveSecondCandles(symbol, date, secondCandles);
                log.info("틱→1초 캔들 집계 완료: symbol={}, date={}, count={}", 
                    symbol, date, secondCandles.size());
            }
            */
            
        } catch (Exception e) {
            log.error("틱→1초 캔들 집계 실패: symbol={}, date={}", symbol, date, e);
            throw new RuntimeException("틱→1초 캔들 집계 실패", e);
        }
    }
    
    /**
     * 여러 날짜의 틱 데이터를 1초 캔들로 집계
     */
    public void aggregateTickToSecondCandles(String symbol, LocalDate fromDate, LocalDate toDate) {
        LocalDate currentDate = fromDate;
        
        while (!currentDate.isAfter(toDate)) {
            try {
                aggregateTickToSecondCandles(symbol, currentDate);
                
                // 너무 빠른 처리 방지를 위한 딜레이
                Thread.sleep(100);
                
            } catch (Exception e) {
                log.error("날짜별 틱→1초 캔들 집계 실패: symbol={}, date={}", symbol, currentDate, e);
            }
            
            currentDate = currentDate.plusDays(1);
        }
    }
    
    /**
     * 틱 데이터 로드
     */
    private List<ChartDataDto.StandardCandle> loadTickData(String symbol, LocalDate date) {
        List<ChartDataDto.StandardCandle> tickData = new ArrayList<>();
        
        try {
            String tickPath = String.format("%s/charts/%s/%s/%s.jsonl", 
                candleProps.hdfs.root, TICK_CHART_TYPE, date.format(DATE_FORMAT), symbol);
            
            Path path = new Path(tickPath);
            
            if (!hdfs.exists(path)) {
                log.debug("틱 데이터 파일이 없음: {}", tickPath);
                return tickData;
            }
            
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(hdfs.open(path)))) {
                
                String line;
                while ((line = reader.readLine()) != null) {
                    try {
                        ChartDataDto.StandardCandle tick = objectMapper.readValue(
                            line, ChartDataDto.StandardCandle.class);
                        
                        // 해당 날짜의 데이터만 필터링
                        if (tick.getTimestamp().toLocalDate().equals(date)) {
                            tickData.add(tick);
                        }
                    } catch (Exception e) {
                        log.warn("틱 데이터 파싱 실패: symbol={}, line={}", symbol, line, e);
                    }
                }
            }
            
            // 시간순 정렬
            tickData.sort(Comparator.comparing(ChartDataDto.StandardCandle::getTimestamp));
            
            log.debug("틱 데이터 로드 완료: symbol={}, date={}, count={}", 
                symbol, date, tickData.size());
            
        } catch (Exception e) {
            log.error("틱 데이터 로드 실패: symbol={}, date={}", symbol, date, e);
        }
        
        return tickData;
    }
    
    /**
     * 틱 데이터를 1초 단위로 그룹화
     */
    private Map<LocalDateTime, List<ChartDataDto.StandardCandle>> groupTicksBySecond(
            List<ChartDataDto.StandardCandle> tickData) {
        
        return tickData.stream()
            .collect(Collectors.groupingBy(
                tick -> tick.getTimestamp().withNano(0), // 초 단위로 절삭
                TreeMap::new, // 시간순 정렬을 위해 TreeMap 사용
                Collectors.toList()
            ));
    }
    
    /**
     * 틱 데이터를 1초 캔들로 집계
     */
    private ChartDataDto.StandardCandle aggregateToSecondCandle(String symbol, LocalDateTime secondTimestamp, 
                                                               List<ChartDataDto.StandardCandle> ticksInSecond) {
        if (ticksInSecond.isEmpty()) {
            return null;
        }
        
        // 시간순 정렬
        ticksInSecond.sort(Comparator.comparing(ChartDataDto.StandardCandle::getTimestamp));
        
        ChartDataDto.StandardCandle firstTick = ticksInSecond.get(0);
        ChartDataDto.StandardCandle lastTick = ticksInSecond.get(ticksInSecond.size() - 1);
        
        // 1초 캔들 생성
        ChartDataDto.StandardCandle secondCandle = new ChartDataDto.StandardCandle();
        secondCandle.setSymbol(symbol);
        secondCandle.setChartType(SECOND_CHART_TYPE);
        secondCandle.setTimestamp(secondTimestamp);
        
        // OHLC 계산 (틱의 경우 현재가를 사용)
        secondCandle.setOpen(firstTick.getClose());    // 해당 초 첫 틱의 가격
        secondCandle.setClose(lastTick.getClose());    // 해당 초 마지막 틱의 가격
        
        // 해당 초 내 최고가/최저가 계산
        double secondHigh = ticksInSecond.stream()
            .mapToDouble(ChartDataDto.StandardCandle::getClose)
            .max().orElse(0.0);
        double secondLow = ticksInSecond.stream()
            .mapToDouble(ChartDataDto.StandardCandle::getClose)
            .min().orElse(0.0);
        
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
        secondCandle.setCreatedAt(LocalDateTime.now());
        
        log.trace("1초 캔들 집계: symbol={}, time={}, ticks={}, open={}, high={}, low={}, close={}, volume={}", 
            symbol, secondTimestamp, ticksInSecond.size(), 
            secondCandle.getOpen(), secondCandle.getHigh(), 
            secondCandle.getLow(), secondCandle.getClose(), secondCandle.getVolume());
        
        return secondCandle;
    }
    
    /**
     * 1초 캔들 데이터 HDFS 저장
     */
    private void saveSecondCandles(String symbol, LocalDate date, List<ChartDataDto.StandardCandle> secondCandles) {
        try {
            // 저장 경로: /lake/candles.krw/charts/s1/{날짜}/{symbol}.jsonl
            String hdfsPath = String.format("%s/charts/%s/%s/%s.jsonl", 
                candleProps.hdfs.root, SECOND_CHART_TYPE, date.format(DATE_FORMAT), symbol);
            
            Path path = new Path(hdfsPath);
            
            // 디렉토리 생성
            Path parentDir = path.getParent();
            if (!hdfs.exists(parentDir)) {
                hdfs.mkdirs(parentDir);
                log.info("1초 캔들 디렉토리 생성: {}", parentDir);
            }
            
            // JSON Lines 형태로 저장
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(hdfs.create(path, true)))) {
                
                for (ChartDataDto.StandardCandle candle : secondCandles) {
                    String json = objectMapper.writeValueAsString(candle);
                    writer.write(json);
                    writer.newLine();
                }
                
                log.info("1초 캔들 데이터 HDFS 저장 완료: path={}, count={}", hdfsPath, secondCandles.size());
            }
            
        } catch (Exception e) {
            log.error("1초 캔들 데이터 HDFS 저장 실패: symbol={}, date={}", symbol, date, e);
            throw new RuntimeException("1초 캔들 HDFS 저장 실패", e);
        }
    }
    
    /**
     * 1초 캔들 존재 여부 확인
     */
    public boolean existsSecondCandle(String symbol, LocalDate date) {
        try {
            String hdfsPath = String.format("%s/charts/%s/%s/%s.jsonl", 
                candleProps.hdfs.root, SECOND_CHART_TYPE, date.format(DATE_FORMAT), symbol);
            
            Path path = new Path(hdfsPath);
            return hdfs.exists(path);
            
        } catch (Exception e) {
            log.error("1초 캔들 존재 여부 확인 실패: symbol={}, date={}", symbol, date, e);
            return false;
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
            log.error("틱→1초 집계기 HDFS 연결 종료 실패", e);
        }
    }
}
