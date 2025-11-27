package com.orderbook.redis;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Redis 연결 관리자
 * 
 * Lettuce Redis 클라이언트를 사용해서 Redis 서버와의 연결을 관리
 * 동기식 Redis 명령어 실행 인터페이스 제공
 * 
 * 주요 기능:
 * - Redis 서버 연결 설정 (인증 포함)
 * - 연결 상태 모니터링
 * - 안전한 연결 종료
 * - 동기식 Redis 명령어 인터페이스 제공
 * 
 */
public class RedisManager {
    private static final Logger LOG = LoggerFactory.getLogger(RedisManager.class);
    
    // Redis 클라이언트 인스턴스
    private RedisClient redisClient;
    // Redis 연결 상태 객체
    private StatefulRedisConnection<String, String> connection;
    // 동기식 Redis 명령어 실행 인터페이스
    private RedisCommands<String, String> syncCommands;
    
    /**
     * RedisManager 생성자
     * Redis 서버에 연결을 설정하고 명령어 인터페이스를 초기화합니다.
     * 
     * @param redisHost Redis 서버 호스트 주소
     * @param redisPort Redis 서버 포트 번호
     * @param password Redis 인증 비밀번호 (null 또는 빈 문자열이면 인증 없음)
     * @throws RuntimeException Redis 연결 실패 시
     */
    public RedisManager(String redisHost, int redisPort, String password) {
        try {
            // Redis URI 생성 (비밀번호 포함)
            RedisURI.Builder uriBuilder = RedisURI.Builder.redis(redisHost, redisPort);
            
            if (password != null && !password.trim().isEmpty()) {
                uriBuilder.withPassword(password.toCharArray());
                LOG.info("Redis connection with authentication to {}:{}", redisHost, redisPort);
            } else {
                LOG.info("Redis connection without authentication to {}:{}", redisHost, redisPort);
            }
            
            RedisURI redisURI = uriBuilder
                .withTimeout(Duration.ofSeconds(10))
                .build();
            
            // Redis 클라이언트 생성 및 연결
            this.redisClient = RedisClient.create(redisURI);
            this.connection = redisClient.connect();
            this.syncCommands = connection.sync();
            
            // 연결 테스트
            String pong = syncCommands.ping();
            LOG.info("Redis connection established successfully. Response: {}", pong);
            
        } catch (Exception e) {
            LOG.error("Failed to establish Redis connection", e);
            throw new RuntimeException("Redis connection failed", e);
        }
    }
    
    /**
     * Redis 동기식 명령어 인터페이스 반환
     * 
     * 이 인터페이스를 통해 Redis의 모든 명령어를 동기적으로 실행할 수 있습니다.
     * 예: SET, GET, SADD, ZADD, DEL 등
     * 
     * @return Redis 동기식 명령어 실행 인터페이스
     */
    public RedisCommands<String, String> getCommands() {
        return syncCommands;
    }
    
    /**
     * Redis 연결 상태 확인
     * 
     * @return 연결이 활성 상태이면 true, 그렇지 않으면 false
     */
    public boolean isConnected() {
        try {
            return connection != null && connection.isOpen();
        } catch (Exception e) {
            LOG.warn("Error checking Redis connection status", e);
            return false;
        }
    }
    
    /**
     * Redis 연결 종료
     * 
     * 안전하게 연결을 닫고 클라이언트 리소스를 정리합니다.
     * Flink Task가 종료될 때 반드시 호출되어야 합니다.
     */
    public void close() {
        try {
            if (connection != null && connection.isOpen()) {
                connection.close();
                LOG.info("Redis connection closed");
            }
            if (redisClient != null) {
                redisClient.shutdown();
                LOG.info("Redis client shutdown");
            }
        } catch (Exception e) {
            LOG.warn("Error while closing Redis connection", e);
        }
    }
}