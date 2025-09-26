package com.jooyeon.market.chart.web;

import com.jooyeon.market.chart.dto.ChartDataDto;
import com.jooyeon.market.chart.service.ChartDataHdfsStorage;
import com.jooyeon.market.chart.service.ChartDataSchedulerService;
import com.jooyeon.market.chart.service.RedisService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Collections;
import java.time.LocalDate;

/**
 * 차트 데이터 관리 컨트롤러
 */
@Slf4j
@RestController
@RequestMapping("/chart")
public class ChartDataController {
    
    @Autowired
    private ChartDataSchedulerService schedulerService;
    
    @Autowired
    private ChartDataHdfsStorage chartDataHdfsStorage;
    
    @Autowired
    private RedisService redisService;
    
    /**
     * 수동 차트 데이터 수집 실행
     */
    @PostMapping("/collect")
    public ResponseEntity<?> manualCollectChartData() {
        try {
            log.info("수동 차트 데이터 수집 요청 받음");
            
            // 비동기로 실행
            new Thread(() -> {
                try {
                    schedulerService.manualCollectChartData();
                } catch (Exception e) {
                    log.error("수동 차트 데이터 수집 중 오류", e);
                }
            }).start();
            
            return ResponseEntity.ok(Map.of(
                "status", "started",
                "message", "차트 데이터 수집이 백그라운드에서 시작되었습니다."
            ));
            
        } catch (Exception e) {
            log.error("수동 차트 데이터 수집 실행 실패", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "차트 데이터 수집 실행 실패: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 수동 연간 캔들 생성 실행
     */
    @PostMapping("/collect/yearly")
    public ResponseEntity<?> manualGenerateYearlyCandles() {
        try {
            log.info("수동 연간 캔들 생성 요청 받음");
            
            // 비동기로 실행
            new Thread(() -> {
                try {
                    schedulerService.manualGenerateYearlyCandles();
                } catch (Exception e) {
                    log.error("수동 연간 캔들 생성 중 오류", e);
                }
            }).start();
            
            return ResponseEntity.ok(Map.of(
                "status", "started",
                "message", "연간 캔들 생성이 백그라운드에서 시작되었습니다."
            ));
            
        } catch (Exception e) {
            log.error("수동 연간 캔들 생성 실행 실패", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "연간 캔들 생성 실행 실패: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 수동 1초 캔들 생성 실행
     */
    @PostMapping("/collect/second")
    public ResponseEntity<?> manualGenerateSecondCandles() {
        try {
            log.info("수동 1초 캔들 생성 요청 받음");
            
            // 비동기로 실행
            new Thread(() -> {
                try {
                    schedulerService.manualGenerateSecondCandles();
                } catch (Exception e) {
                    log.error("수동 1초 캔들 생성 중 오류", e);
                }
            }).start();
            
            return ResponseEntity.ok(Map.of(
                "status", "started",
                "message", "1초 캔들 생성이 백그라운드에서 시작되었습니다."
            ));
            
        } catch (Exception e) {
            log.error("수동 1초 캔들 생성 실행 실패", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "1초 캔들 생성 실행 실패: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 특정 종목의 1초 캔들 생성 (기간 지정)
     */
    @PostMapping("/collect/second/{symbol}")
    public ResponseEntity<?> generateSecondCandlesForSymbol(
            @PathVariable String symbol,
            @RequestParam(defaultValue = "7") int days) {
        try {
            log.info("특정 종목 1초 캔들 생성 요청: symbol={}, days={}", symbol, days);
            
            LocalDate toDate = LocalDate.now();
            LocalDate fromDate = toDate.minusDays(days);
            
            // 비동기로 실행
            new Thread(() -> {
                try {
                    schedulerService.generateSecondCandlesForSymbol(symbol, fromDate, toDate);
                } catch (Exception e) {
                    log.error("특정 종목 1초 캔들 생성 중 오류: symbol={}", symbol, e);
                }
            }).start();
            
            return ResponseEntity.ok(Map.of(
                "status", "started",
                "symbol", symbol,
                "fromDate", fromDate.toString(),
                "toDate", toDate.toString(),
                "message", "특정 종목의 1초 캔들 생성이 백그라운드에서 시작되었습니다."
            ));
            
        } catch (Exception e) {
            log.error("특정 종목 1초 캔들 생성 실행 실패: symbol={}", symbol, e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "symbol", symbol,
                "message", "특정 종목 1초 캔들 생성 실행 실패: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 특정 종목의 전체 연간 캔들 생성
     */
    @PostMapping("/collect/yearly/{symbol}")
    public ResponseEntity<?> generateAllYearlyCandlesForSymbol(@PathVariable String symbol) {
        try {
            log.info("특정 종목 전체 연간 캔들 생성 요청: symbol={}", symbol);
            
            // 비동기로 실행
            new Thread(() -> {
                try {
                    schedulerService.generateAllYearlyCandlesForSymbol(symbol);
                } catch (Exception e) {
                    log.error("특정 종목 연간 캔들 생성 중 오류: symbol={}", symbol, e);
                }
            }).start();
            
            return ResponseEntity.ok(Map.of(
                "status", "started",
                "symbol", symbol,
                "message", "특정 종목의 전체 연간 캔들 생성이 백그라운드에서 시작되었습니다."
            ));
            
        } catch (Exception e) {
            log.error("특정 종목 연간 캔들 생성 실행 실패: symbol={}", symbol, e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "symbol", symbol,
                "message", "특정 종목 연간 캔들 생성 실행 실패: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 특정 기간의 차트 데이터 조회
     */
    @GetMapping("/data/{symbol}/{chartType}")
    public ResponseEntity<?> getChartData(
            @PathVariable String symbol,
            @PathVariable String chartType,
            @RequestParam String fromDate,
            @RequestParam String toDate) {
        try {
            LocalDate from = LocalDate.parse(fromDate);
            LocalDate to = LocalDate.parse(toDate);
            
            List<ChartDataDto.StandardCandle> candles = chartDataHdfsStorage.getChartData(symbol, chartType, from, to);
            
            return ResponseEntity.ok(Map.of(
                "status", "success",
                "symbol", symbol,
                "chartType", chartType,
                "fromDate", fromDate,
                "toDate", toDate,
                "count", candles.size(),
                "data", candles
            ));
            
        } catch (Exception e) {
            log.error("차트 데이터 조회 실패: symbol={}, chartType={}, from={}, to={}", 
                symbol, chartType, fromDate, toDate, e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "차트 데이터 조회 실패: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 스케줄러 상태 확인
     */
    @GetMapping("/status")
    public ResponseEntity<?> getSchedulerStatus() {
        return ResponseEntity.ok(Map.of(
            "status", "running",
            "message", "차트 데이터 스케줄러가 실행 중입니다. (매일 01:00 자동 실행)",
            "endpoints", Map.of(
                "collectCharts", "/chart/collect (POST)",
                "generateSecond", "/chart/collect/second (POST)",
                "generateSecondForSymbol", "/chart/collect/second/{symbol}?days=7 (POST)",
                "generateYearly", "/chart/collect/yearly (POST)",
                "generateYearlyForSymbol", "/chart/collect/yearly/{symbol} (POST)",
                "getChartData", "/chart/data/{symbol}/{chartType}?fromDate=yyyy-MM-dd&toDate=yyyy-MM-dd (GET)"
            )
        ));
    }
    
    /**
     * 특정 종목의 최신 tick 데이터 조회
     */
    @GetMapping("/tick/{symbol}")
    public ResponseEntity<?> getLatestTick(@PathVariable String symbol) {
        try {
            log.info("최신 tick 데이터 조회 요청: {}", symbol);
            
            Map<String, String> tickData = redisService.getLatestTick(symbol);
            
            if (tickData.isEmpty()) {
                return ResponseEntity.ok(Map.of(
                    "status", "not_found",
                    "message", "해당 종목의 tick 데이터를 찾을 수 없습니다.",
                    "symbol", symbol,
                    "data", Collections.emptyMap()
                ));
            }
            
            return ResponseEntity.ok(Map.of(
                "status", "success",
                "message", "최신 tick 데이터를 성공적으로 조회했습니다.",
                "symbol", symbol,
                "data", tickData
            ));
            
        } catch (Exception e) {
            log.error("최신 tick 데이터 조회 중 오류: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "tick 데이터 조회 중 오류가 발생했습니다: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 여러 종목의 최신 tick 데이터 일괄 조회
     */
    @PostMapping("/tick/batch")
    public ResponseEntity<?> getLatestTicks(@RequestBody List<String> symbols) {
        try {
            log.info("여러 종목의 최신 tick 데이터 조회 요청: {} 개 종목", symbols.size());
            
            Map<String, Map<String, String>> tickDataMap = redisService.getLatestTicks(symbols);
            
            return ResponseEntity.ok(Map.of(
                "status", "success",
                "message", "tick 데이터를 성공적으로 조회했습니다.",
                "requested_count", symbols.size(),
                "found_count", tickDataMap.size(),
                "data", tickDataMap
            ));
            
        } catch (Exception e) {
            log.error("여러 종목 tick 데이터 조회 중 오류: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "tick 데이터 조회 중 오류가 발생했습니다: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 모든 종목의 최신 tick 데이터 조회
     */
    @GetMapping("/tick/all")
    public ResponseEntity<?> getAllLatestTicks() {
        try {
            log.info("모든 종목의 최신 tick 데이터 조회 요청");
            
            Map<String, Map<String, String>> allTickData = redisService.getAllLatestTicks();
            
            return ResponseEntity.ok(Map.of(
                "status", "success",
                "message", "모든 종목의 tick 데이터를 성공적으로 조회했습니다.",
                "total_count", allTickData.size(),
                "data", allTickData
            ));
            
        } catch (Exception e) {
            log.error("모든 종목 tick 데이터 조회 중 오류: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "tick 데이터 조회 중 오류가 발생했습니다: " + e.getMessage()
            ));
        }
    }
    
    /**
     * 특정 종목의 최신 호가(OrderBook) 조회
     */
    @GetMapping("/orderbook/{symbol}")
    public ResponseEntity<?> getLatestOrderBook(@PathVariable String symbol) {
        try {
            log.info("최신 orderbook 조회 요청: {}", symbol);
            Map<String, String> ob = redisService.getLatestOrderBook(symbol);
            if (ob.isEmpty()) {
                return ResponseEntity.ok(Map.of(
                    "status", "not_found",
                    "message", "해당 종목의 orderbook 데이터를 찾을 수 없습니다.",
                    "symbol", symbol,
                    "data", Collections.emptyMap()
                ));
            }
            return ResponseEntity.ok(Map.of(
                "status", "success",
                "symbol", symbol,
                "data", ob
            ));
        } catch (Exception e) {
            log.error("orderbook 조회 중 오류: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "orderbook 조회 중 오류가 발생했습니다: " + e.getMessage()
            ));
        }
    }

    /**
     * Redis 연결 상태 확인
     */
    @GetMapping("/redis/status")
    public ResponseEntity<?> getRedisStatus() {
        try {
            boolean isConnected = redisService.isConnected();
            
            return ResponseEntity.ok(Map.of(
                "status", isConnected ? "connected" : "disconnected",
                "message", isConnected ? "Redis 연결이 정상입니다." : "Redis 연결이 끊어졌습니다.",
                "connected", isConnected
            ));
            
        } catch (Exception e) {
            log.error("Redis 상태 확인 중 오류: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "error",
                "message", "Redis 상태 확인 중 오류가 발생했습니다: " + e.getMessage()
            ));
        }
    }
}
