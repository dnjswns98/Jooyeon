package com.jooyeon.market.chart.service;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.api.StatefulRedisConnection;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Redis 연동 서비스
 * 최신 tick 데이터 조회를 위한 Redis 연결 관리
 */
@Slf4j
@Service
public class RedisService {
    
    @Value("${redis.host:localhost}")
    private String redisHost;
    
    @Value("${redis.port:6379}")
    private int redisPort;
    
    @Value("${redis.password:}")
    private String redisPassword;
    
    private RedisClient client;
    private StatefulRedisConnection<String, String> connection;
    private RedisCommands<String, String> cmd;
    private volatile boolean isConnected = false;
    
    @PostConstruct
    public void initializeConnection() {
        try {
            RedisURI redisUri;
            if (redisPassword != null && !redisPassword.trim().isEmpty()) {
                // 패스워드가 있는 경우 (prod 환경)
                redisUri = RedisURI.Builder
                    .redis(redisHost, redisPort)
                    .withPassword(redisPassword.toCharArray())
                    .withTimeout(Duration.ofSeconds(10))
                    .build();
            } else {
                // 패스워드가 없는 경우 (dev 환경)
                redisUri = RedisURI.create("redis://" + redisHost + ":" + redisPort);
            }
            
            this.client = RedisClient.create(redisUri);
            this.connection = client.connect();
            this.cmd = connection.sync();
            
            // 연결 테스트
            cmd.ping();
            this.isConnected = true;
            log.info("[RedisService] Connected to Redis at {}:{}", redisHost, redisPort);
            
        } catch (Exception e) {
            log.error("[RedisService] Failed to connect to Redis: {}", e.getMessage());
            this.isConnected = false;
        }
    }
    
    @PreDestroy
    public void shutdown() {
        try {
            if (connection != null) {
                connection.close();
            }
            if (client != null) {
                client.shutdown();
            }
            log.info("[RedisService] Redis connection shutdown completed");
        } catch (Exception e) {
            log.error("[RedisService] Error during shutdown: {}", e.getMessage());
        }
    }
    
    /**
     * 특정 종목의 최신 tick 데이터 조회
     */
    public Map<String, String> getLatestTick(String symbol) {
        if (!isConnected) {
            log.warn("[RedisService] Redis connection not available");
            return Collections.emptyMap();
        }
        
        try {
            String key = "tick:" + symbol;
            return cmd.hgetall(key);
        } catch (Exception e) {
            log.error("[RedisService] Failed to get latest tick for symbol {}: {}", symbol, e.getMessage());
            return Collections.emptyMap();
        }
    }
    
    /**
     * 여러 종목의 최신 tick 데이터 일괄 조회
     */
    public Map<String, Map<String, String>> getLatestTicks(List<String> symbols) {
        if (!isConnected) {
            log.warn("[RedisService] Redis connection not available");
            return Collections.emptyMap();
        }
        
        Map<String, Map<String, String>> result = new HashMap<>();
        
        try {
            // 파이프라인을 사용하여 일괄 조회
            for (String symbol : symbols) {
                String key = "tick:" + symbol;
                Map<String, String> tickData = cmd.hgetall(key);
                if (!tickData.isEmpty()) {
                    result.put(symbol, tickData);
                }
            }
            
            log.debug("[RedisService] Retrieved latest ticks for {} symbols, found {} with data", 
                     symbols.size(), result.size());
            
        } catch (Exception e) {
            log.error("[RedisService] Failed to get latest ticks for symbols: {}", e.getMessage());
        }
        
        return result;
    }
    
    /**
     * Redis에 저장된 모든 tick 키 조회 (tick:* 패턴)
     */
    public List<String> getAllTickKeys() {
        if (!isConnected) {
            log.warn("[RedisService] Redis connection not available");
            return Collections.emptyList();
        }
        
        try {
            return cmd.keys("tick:*");
        } catch (Exception e) {
            log.error("[RedisService] Failed to get all tick keys: {}", e.getMessage());
            return Collections.emptyList();
        }
    }
    
    /**
     * 모든 종목의 최신 tick 데이터 조회
     */
    public Map<String, Map<String, String>> getAllLatestTicks() {
        if (!isConnected) {
            log.warn("[RedisService] Redis connection not available");
            return Collections.emptyMap();
        }
        
        Map<String, Map<String, String>> result = new HashMap<>();
        
        try {
            List<String> tickKeys = getAllTickKeys();
            log.info("[RedisService] Found {} tick keys in Redis", tickKeys.size());
            
            for (String key : tickKeys) {
                Map<String, String> tickData = cmd.hgetall(key);
                if (!tickData.isEmpty()) {
                    // key에서 symbol 추출 (tick:SYMBOL 형태)
                    String symbol = key.substring(5); // "tick:" 제거
                    result.put(symbol, tickData);
                }
            }
            
            log.info("[RedisService] Retrieved latest ticks for {} symbols", result.size());
            
        } catch (Exception e) {
            log.error("[RedisService] Failed to get all latest ticks: {}", e.getMessage());
        }
        
        return result;
    }
    
    /**
     * Redis 연결 상태 확인
     */
    public boolean isConnected() {
        return isConnected;
    }

    /**
     * 최신 OrderBook(HSET ob:{symbol}) 조회
     */
    public Map<String, String> getLatestOrderBook(String symbol) {
        if (!isConnected) {
            log.warn("[RedisService] Redis connection not available");
            return Collections.emptyMap();
        }
        try {
            String key = "ob:" + symbol;
            return cmd.hgetall(key);
        } catch (Exception e) {
            log.error("[RedisService] Failed to get latest orderbook for {}: {}", symbol, e.getMessage());
            return Collections.emptyMap();
        }
    }
}
