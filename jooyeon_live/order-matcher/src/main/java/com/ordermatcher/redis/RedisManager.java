package com.ordermatcher.redis;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

public class RedisManager {
    private static final Logger LOG = LoggerFactory.getLogger(RedisManager.class);
    
    private RedisClient redisClient;
    private StatefulRedisConnection<String, String> connection;
    private RedisCommands<String, String> syncCommands;
    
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
    
    public RedisCommands<String, String> getCommands() {
        return syncCommands;
    }
    
    public boolean isConnected() {
        try {
            return connection != null && connection.isOpen();
        } catch (Exception e) {
            LOG.warn("Error checking Redis connection status", e);
            return false;
        }
    }
    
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