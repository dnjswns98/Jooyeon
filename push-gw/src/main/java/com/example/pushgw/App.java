package com.example.pushgw;

import io.vertx.core.Vertx;

public class App {
  public static void main(String[] args) {
    String bootstrap = env("KAFKA_BOOTSTRAP","kafka:9092");
    String topicCandles = env("CANDLES_TOPIC","candles.krw");
    String topicTrades   = env("TRADES_TOPIC","ticks.trades.krw");  // ✅ 체결 전용
    String topicQuotes   = env("QUOTES_TOPIC","ticks.quotes.krw");
    String redisHost    = env("REDIS_HOST","redis");
    int redisPort       = Integer.parseInt(env("REDIS_PORT","6379"));
    int httpPort        = Integer.parseInt(env("HTTP_PORT","9000"));
    int flushMs         = Integer.parseInt(env("FLUSH_MS","15")); // coalescing 10~20ms 권장

    Vertx vertx = Vertx.vertx();

    RedisBus redis = new RedisBus(redisHost, redisPort);
    WsServer ws = new WsServer(vertx, httpPort, flushMs, redis);
    Distributor dist = new Distributor(ws, redis);

    KafkaLoop loop = new KafkaLoop(bootstrap, topicCandles, topicTrades, topicQuotes, dist);
    new Thread(loop, "kafka-loop").start();

    System.out.println("[push-gw] started : http ws port=" + httpPort
        + " | candles=" + topicCandles
        + " | trades=" + topicTrades
        + " | quotes=" + topicQuotes);
  }

  static String env(String k, String d){ var v=System.getenv(k); return v==null?d:v; }
}
