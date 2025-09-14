package com.example.pushgw;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.sync.RedisCommands;

import java.util.HashMap;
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

  // candle:{tf}:{symbol} -> HSET(...)
  public void upsertCandle(String tf, String symbol, Map<String,String> fields) {
    String key = "candle:" + tf + ":" + symbol;
    cmd.hset(key, fields);
    cmd.publish("candles:" + tf, Jsons.toJson(fields)); // 브로드캐스트(원하면 끌 수 있음)
  }

  // tick:{symbol} -> latest {p,v,t}
  public void upsertTick(String symbol, long p, long v, long t) {
    String key = "tick:" + symbol;
    Map<String,String> m = new HashMap<>();
    m.put("type", "tick");                // ✅ 추가
    m.put("symbol", symbol);
    m.put("p", String.valueOf(p));
    m.put("v", String.valueOf(v));
    m.put("t", String.valueOf(t));
    cmd.hset(key, m);
    cmd.publish("ticks", Jsons.toJson(m));
  }

  public void upsertOrderBook(String symbol, Map<String,String> fields){
    cmd.hset("ob:"+symbol, fields);           // Hash 저장
    cmd.publish("orderbook", Jsons.toJson(fields)); // 필요시 pub/sub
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
