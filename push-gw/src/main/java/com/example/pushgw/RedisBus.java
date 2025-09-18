package com.example.pushgw;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.sync.RedisCommands;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RedisBus {
  private final RedisClient client;
  final RedisCommands<String,String> cmd;

  //public RedisBus(String host, int port) {
  //  this.client = RedisClient.create("redis://" + host + ":" + port);
  //  this.cmd = client.connect().sync();
  //}

  public RedisBus(String host, int port) {
    String redisPassword = System.getenv("REDIS_PASSWORD");
    
    if (redisPassword != null && !redisPassword.trim().isEmpty()) {
      // 패스워드가 있는 경우 (prod 환경)
      RedisURI redisUri = RedisURI.Builder
          .redis(host, port)
          .withPassword(redisPassword.toCharArray())
          .build();
      this.client = RedisClient.create(redisUri);
    } else {
      // 패스워드가 없는 경우 (dev 환경)
      this.client = RedisClient.create("redis://" + host + ":" + port);
    }
    
    this.cmd = client.connect().sync();
  }

  // 최근 N개 유지 개수 (환경변수로 조절 가능)
  private static final int KEEP_N = Integer.parseInt(
      System.getenv().getOrDefault("CANDLE_KEEP", "720")  // 1분봉 기준 12시간
  );

  // candle:{tf}:{symbol} -> HSET(...)
  public void upsertCandle(String tf, String symbol, Map<String,String> fields) {
    String key = "candle:" + tf + ":" + symbol;
    cmd.hset(key, fields);
    cmd.publish("candles:" + tf, Jsons.stringify(fields)); // 브로드캐스트(원하면 끌 수 있음)
  }

  // ✅ 히스토리 누적 (ZSET: score=windowStart, member=JSON)
  public void appendCandleHist(String tf, String symbol, Map<String,String> fields) {
    String zkey = "candles:" + tf + ":" + symbol;
    String json = Jsons.stringify(fields);
    double score = Double.parseDouble(fields.get("windowStart"));

    cmd.zadd(zkey, score, json);

    // 용량 제한: 뒤에서 KEEP_N개만 남기기 (오래된 것부터 제거)
    long size = cmd.zcard(zkey);
    if (size > KEEP_N) {
      cmd.zremrangebyrank(zkey, 0, size - KEEP_N - 1);
    }
  }

  // ✅ 최근 N개 조회 (오름차순 반환되도록 reverse 후 뒤집기)
  public List<String> lastCandlesAsc(String tf, String symbol, int n) {
    String zkey = "candles:" + tf + ":" + symbol;
    List<String> rev = cmd.zrevrange(zkey, 0, n - 1);  // 최신→과거
    Collections.reverse(rev);                          // 과거→최신
    return rev;
  }

  // tick:{symbol} -> latest {p,v,t}
  public void upsertTick(String symbol, long ts, long price, long vol, String side, long change, String changePercent) {
    String key = "tick:" + symbol;
    Map<String,String> m = new HashMap<>();
    m.put("type", "tick");                // ✅ 추가
    m.put("symbol", symbol);
    m.put("ts", String.valueOf(ts));
    m.put("price", String.valueOf(price));
    m.put("volume", String.valueOf(vol));
    m.put("side", side);
    m.put("changePercent", changePercent);
    m.put("change", String.valueOf(change));
    cmd.hset(key, m);
    cmd.publish("ticks", Jsons.stringify(m));
  }

  public void upsertOrderBook(String symbol, Map<String,String> fields){
    cmd.hset("ob:"+symbol, fields);           // Hash 저장
    cmd.publish("orderbook", Jsons.stringify(fields)); // 필요시 pub/sub
  }

  public Map<String,String> getCandle(String tf, String symbol) {
    return cmd.hgetall("candle:" + tf + ":" + symbol);
  }

  public Map<String,String> getTick(String symbol) {
    return cmd.hgetall("tick:" + symbol);
  }

  public Map<String,String> hgetAll(String key) {
        return cmd.hgetall(key);
    }

}
