package com.example.pushgw;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.RedisException;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class RedisBus {
  private RedisClient client;
  private StatefulRedisConnection<String, String> connection;
  private RedisCommands<String,String> cmd;
  private final ScheduledExecutorService reconnectExecutor;
  private final String host;
  private final int port;
  private final String redisPassword;
  private volatile boolean isConnected = false;

  public RedisBus(String host, int port) {
    this.host = host;
    this.port = port;
    this.redisPassword = System.getenv("REDIS_PASSWORD");
    this.reconnectExecutor = Executors.newScheduledThreadPool(1);
    
    initializeConnection();
    
    // 주기적으로 연결 상태 확인 및 재연결 (30초마다)
    reconnectExecutor.scheduleAtFixedRate(this::checkAndReconnect, 30, 30, TimeUnit.SECONDS);
  }

  private void initializeConnection() {
    try {
      if (redisPassword != null && !redisPassword.trim().isEmpty()) {
        // 패스워드가 있는 경우 (prod 환경)
        RedisURI redisUri = RedisURI.Builder
            .redis(host, port)
            .withPassword(redisPassword.toCharArray())
            .withTimeout(java.time.Duration.ofSeconds(10))
            .build();
        this.client = RedisClient.create(redisUri);
      } else {
        // 패스워드가 없는 경우 (dev 환경)
        this.client = RedisClient.create("redis://" + host + ":" + port);
      }
      
      this.connection = client.connect();
      this.cmd = connection.sync();
      
      // 연결 테스트
      cmd.ping();
      this.isConnected = true;
      System.out.println("[RedisBus] Connected to Redis at " + host + ":" + port);
      
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to connect to Redis: " + e.getMessage());
      this.isConnected = false;
      // 재연결 시도 (5초 후)
      reconnectExecutor.schedule(this::initializeConnection, 5, TimeUnit.SECONDS);
    }
  }

  private void checkAndReconnect() {
    if (!isConnected) {
      System.out.println("[RedisBus] Attempting to reconnect to Redis...");
      initializeConnection();
      return;
    }
    
    try {
      // 연결 상태 확인
      cmd.ping();
    } catch (Exception e) {
      System.err.println("[RedisBus] Redis connection lost: " + e.getMessage());
      this.isConnected = false;
      try {
        if (connection != null) {
          connection.close();
        }
      } catch (Exception closeException) {
        System.err.println("[RedisBus] Error closing Redis connection: " + closeException.getMessage());
      }
      // 즉시 재연결 시도
      initializeConnection();
    }
  }

  private void ensureConnected() {
    if (!isConnected) {
      throw new RedisException("Redis connection is not available");
    }
  }

  // 최근 N개 유지 개수 (환경변수로 조절 가능)
  private static final int KEEP_N = Integer.parseInt(
      System.getenv().getOrDefault("CANDLE_KEEP", "720")  // 1분봉 기준 12시간
  );

  // candle:{tf}:{symbol} -> HSET(...)
  public void upsertCandle(String tf, String symbol, Map<String,String> fields) {
    try {
      ensureConnected();
      String key = "candle:" + tf + ":" + symbol;
      cmd.hset(key, fields);
      cmd.publish("candles:" + tf, Jsons.stringify(fields)); // 브로드캐스트(원하면 끌 수 있음)
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to upsert candle: " + e.getMessage());
      isConnected = false;
    }
  }

  // ✅ 히스토리 누적 (ZSET: score=windowStart, member=JSON)
  public void appendCandleHist(String tf, String symbol, Map<String,String> fields) {
    try {
      ensureConnected();
      String zkey = "candles:" + tf + ":" + symbol;
      String json = Jsons.stringify(fields);
      double score = Double.parseDouble(fields.get("windowStart"));

      cmd.zadd(zkey, score, json);

      // 용량 제한: 뒤에서 KEEP_N개만 남기기 (오래된 것부터 제거)
      long size = cmd.zcard(zkey);
      if (size > KEEP_N) {
        cmd.zremrangebyrank(zkey, 0, size - KEEP_N - 1);
      }
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to append candle history: " + e.getMessage());
      isConnected = false;
    }
  }

  // ✅ 최근 N개 조회 (오름차순 반환되도록 reverse 후 뒤집기)
  public List<String> lastCandlesAsc(String tf, String symbol, int n) {
    try {
      ensureConnected();
      String zkey = "candles:" + tf + ":" + symbol;
      List<String> rev = cmd.zrevrange(zkey, 0, n - 1);  // 최신→과거
      Collections.reverse(rev);                          // 과거→최신
      return rev;
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to get last candles: " + e.getMessage());
      isConnected = false;
      return Collections.emptyList();
    }
  }

  // tick:{symbol} -> latest {p,v,t}
  public void upsertTick(String symbol, long ts, long price, long vol, String side, long change, String changePercent, long acmlVol, long acmlTrPbmn, String cttr) {
    try {
      ensureConnected();
      String key = "tick:" + symbol;
      Map<String,String> m = new HashMap<>();
      m.put("type", "tick");                
      m.put("symbol", symbol);
      m.put("ts", String.valueOf(ts));
      m.put("price", String.valueOf(price));
      m.put("volume", String.valueOf(vol));
      m.put("side", side);
      m.put("changePercent", changePercent);
      m.put("change", String.valueOf(change));
      m.put("acmlVol", String.valueOf(acmlVol));
      m.put("acmlTrPbmn", String.valueOf(acmlTrPbmn));
      m.put("cttr", cttr);
      cmd.hset(key, m);
      cmd.publish("ticks", Jsons.stringify(m));
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to upsert tick: " + e.getMessage());
      isConnected = false;
    }
  }

  public void upsertOrderBook(String symbol, Map<String,String> fields){
    try {
      ensureConnected();
      cmd.hset("ob:"+symbol, fields);           // Hash 저장
      cmd.publish("orderbook", Jsons.stringify(fields)); // 필요시 pub/sub
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to upsert orderbook: " + e.getMessage());
      isConnected = false;
    }
  }

  public Map<String,String> getCandle(String tf, String symbol) {
    try {
      ensureConnected();
      return cmd.hgetall("candle:" + tf + ":" + symbol);
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to get candle: " + e.getMessage());
      isConnected = false;
      return Collections.emptyMap();
    }
  }

  public Map<String,String> getTick(String symbol) {
    try {
      ensureConnected();
      return cmd.hgetall("tick:" + symbol);
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to get tick: " + e.getMessage());
      isConnected = false;
      return Collections.emptyMap();
    }
  }

  public Map<String,String> hgetAll(String key) {
    try {
      ensureConnected();
      return cmd.hgetall(key);
    } catch (Exception e) {
      System.err.println("[RedisBus] Failed to hgetall: " + e.getMessage());
      isConnected = false;
      return Collections.emptyMap();
    }
  }

  // 리소스 정리
  public void shutdown() {
    try {
      reconnectExecutor.shutdown();
      if (!reconnectExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
        reconnectExecutor.shutdownNow();
      }
      if (connection != null) {
        connection.close();
      }
      if (client != null) {
        client.shutdown();
      }
      System.out.println("[RedisBus] Redis connection shutdown completed");
    } catch (Exception e) {
      System.err.println("[RedisBus] Error during shutdown: " + e.getMessage());
    }
  }

}
