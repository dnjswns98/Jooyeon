package com.jooyeon.market.chart.service;

import com.jooyeon.market.chart.dto.ChartDataDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 차트 데이터 처리 서비스
 */
@Slf4j
@Service
public class ChartDataProcessor {
    
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HHmmss");
    
    /**
     * DB증권 차트 응답을 표준 캔들 데이터로 변환
     */
    public List<ChartDataDto.StandardCandle> convertToStandardCandles(
            String symbol, String chartType, ChartDataDto.ChartResponse response) {
        
        List<ChartDataDto.StandardCandle> candles = new ArrayList<>();
        
        if (response == null || response.getOutput() == null) {
            log.warn("차트 응답 데이터가 없음: symbol={}, chartType={}", symbol, chartType);
            return candles;
        }
        
        LocalDateTime now = LocalDateTime.now();
        
        for (ChartDataDto.ChartData data : response.getOutput()) {
            try {
                ChartDataDto.StandardCandle candle = new ChartDataDto.StandardCandle();
                
                candle.setSymbol(symbol);
                candle.setChartType(chartType);
                candle.setCreatedAt(now);
                
                // 시간 설정
                LocalDateTime timestamp = parseTimestamp(data, chartType);
                candle.setTimestamp(timestamp);
                
                // 가격 데이터 설정
                candle.setOpen(parseDouble(data.getOprc()));
                candle.setHigh(parseDouble(data.getHprc()));
                candle.setLow(parseDouble(data.getLprc()));
                candle.setClose(parseDouble(data.getPrpr()));
                
                // 거래량 설정: 월/년(M/Y)은 누적체결거래량(AcmlVol), 그 외는 체결거래량(CntgVol) 우선
                long vol;
                if ("M".equals(chartType) || "Y".equals(chartType)) {
                    vol = parseLong(data.getAcmlVol());
                } else {
                    vol = parseLong(data.getCntgVol());
                    if (vol == 0L) vol = parseLong(data.getAcmlVol()); // 백업
                }
                candle.setVolume(vol);
                candle.setValue(0L); // 거래대금 정보가 없으므로 0으로 설정
                
                // @chart/ 과거 캔들은 모두 완성된 캔들
                candle.setIsFinal(true);
                candle.setWm(0L);
                
                candles.add(candle);
                
            } catch (Exception e) {
                log.error("차트 데이터 변환 실패: symbol={}, chartType={}, data={}", 
                    symbol, chartType, data, e);
            }
        }
        
        log.info("차트 데이터 변환 완료: symbol={}, chartType={}, count={}", 
            symbol, chartType, candles.size());
        
        return candles;
    }
    
    /**
     * 틱 차트 데이터 변환
     */
    public List<ChartDataDto.StandardCandle> convertTickDataToCandles(
            String symbol, List<ChartDataDto.TickChartData> tickData) {
        
        List<ChartDataDto.StandardCandle> candles = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        
        for (ChartDataDto.TickChartData tick : tickData) {
            try {
                ChartDataDto.StandardCandle candle = new ChartDataDto.StandardCandle();
                
                candle.setSymbol(symbol);
                candle.setChartType("T");
                candle.setCreatedAt(now);
                
                // 틱 시간 파싱 (HHMMSS)
                LocalDateTime timestamp = parseTickTimestamp(tick.getStckCntgHour());
                candle.setTimestamp(timestamp);
                
                // 틱의 경우 현재가를 모든 가격으로 설정
                double price = parseDouble(tick.getStckPrpr());
                candle.setOpen(price);
                candle.setHigh(price);
                candle.setLow(price);
                candle.setClose(price);
                
                // 체결거래량
                candle.setVolume(parseLong(tick.getCntgVol()));
                candle.setValue(parseLong(tick.getCntgVal()));
                
                // 틱 데이터는 실시간 부분 캔들
                candle.setIsFinal(false);
                candle.setWm(0L);
                
                candles.add(candle);
                
            } catch (Exception e) {
                log.error("틱 데이터 변환 실패: symbol={}, tick={}", symbol, tick, e);
            }
        }
        
        return candles;
    }
    
    private LocalDateTime parseTimestamp(ChartDataDto.ChartData data, String chartType) {
        try {
            String dateStr = data.getDate(); // YYYYMMDD
            LocalDate date = LocalDate.parse(dateStr, DATE_FORMAT);
            
            // 분차트의 경우 시간 정보도 포함
            if (chartType.contains("m") && data.getHour() != null && !data.getHour().isEmpty()) {
                String timeStr = data.getHour(); // HHMMSS
                return date.atTime(
                    Integer.parseInt(timeStr.substring(0, 2)),  // hour
                    Integer.parseInt(timeStr.substring(2, 4)),  // minute
                    Integer.parseInt(timeStr.substring(4, 6))   // second
                );
            } else {
                // 일/주/월차트는 9시로 설정
                return date.atTime(9, 0, 0);
            }
            
        } catch (Exception e) {
            log.error("타임스탬프 파싱 실패: data={}, chartType={}", data, chartType, e);
            return LocalDateTime.now();
        }
    }
    
    private LocalDateTime parseTickTimestamp(String timeStr) {
        try {
            LocalDate today = LocalDate.now();
            
            if (timeStr != null && timeStr.length() >= 6) {
                return today.atTime(
                    Integer.parseInt(timeStr.substring(0, 2)),  // hour
                    Integer.parseInt(timeStr.substring(2, 4)),  // minute
                    Integer.parseInt(timeStr.substring(4, 6))   // second
                );
            } else {
                return LocalDateTime.now();
            }
        } catch (Exception e) {
            log.error("틱 타임스탬프 파싱 실패: timeStr={}", timeStr, e);
            return LocalDateTime.now();
        }
    }
    
    private double parseDouble(String str) {
        try {
            if (str == null || str.trim().isEmpty()) {
                return 0.0;
            }
            return Double.parseDouble(str.trim());
        } catch (NumberFormatException e) {
            log.warn("숫자 파싱 실패: {}", str);
            return 0.0;
        }
    }
    
    private long parseLong(String str) {
        try {
            if (str == null || str.trim().isEmpty()) {
                return 0L;
            }
            return Long.parseLong(str.trim());
        } catch (NumberFormatException e) {
            log.warn("정수 파싱 실패: {}", str);
            return 0L;
        }
    }
}
