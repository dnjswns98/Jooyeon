package com.example.pushgw;

import io.vertx.core.Vertx;

public class App {
  private static WsServer wsServer;
  private static RedisBus redisBus;
  private static Vertx vertx;

  public static void main(String[] args) {
    String bootstrap = env("KAFKA_BOOTSTRAP","kafka:9092");
    String topicCandles = env("CANDLES_TOPIC","candles.krw");
    String topicTrades   = env("TRADES_TOPIC","ticks.trades.krw");  // ✅ 체결 전용
    String topicQuotes   = env("QUOTES_TOPIC","ticks.quotes.krw");
    String redisHost    = env("REDIS_HOST","redis");
    int redisPort       = parseInt(env("REDIS_PORT","6379"), 6379);
    int httpPort        = parseInt(env("HTTP_PORT","9000"), 9000);
    int flushMs         = parseInt(env("FLUSH_MS","15"), 15); // coalescing 10~20ms 권장

    vertx = Vertx.vertx();

    try {
      redisBus = new RedisBus(redisHost, redisPort);
      wsServer = new WsServer(vertx, httpPort, flushMs, redisBus);
      Distributor dist = new Distributor(wsServer, redisBus);

      KafkaLoop loop = new KafkaLoop(bootstrap, topicCandles, topicTrades, topicQuotes, dist);
      Thread kafkaThread = new Thread(loop, "kafka-loop");
      kafkaThread.start();

      System.out.println("[push-gw] started : http ws port=" + httpPort
          + " | candles=" + topicCandles
          + " | trades=" + topicTrades
          + " | quotes=" + topicQuotes);

      // 종료 시그널 처리
      Runtime.getRuntime().addShutdownHook(new Thread(() -> {
        System.out.println("[push-gw] Shutting down...");
        shutdown();
      }));

      // 메인 스레드 대기
      kafkaThread.join();
      
    } catch (Exception e) {
      System.err.println("[push-gw] Failed to start: " + e.getMessage());
      e.printStackTrace();
      shutdown();
      System.exit(1);
    }
  }

  private static void shutdown() {
    try {
      if (wsServer != null) {
        wsServer.shutdown();
      }
      if (redisBus != null) {
        redisBus.shutdown();
      }
      if (vertx != null) {
        vertx.close();
      }
      System.out.println("[push-gw] Shutdown completed");
    } catch (Exception e) {
      System.err.println("[push-gw] Error during shutdown: " + e.getMessage());
      e.printStackTrace();
    }
  }

  static String env(String k, String d){ 
    var v = System.getenv(k); 
    return v == null ? d : v; 
  }
  
  static int parseInt(String value, int defaultValue) {
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException e) {
      System.err.println("[push-gw] Invalid integer value: " + value + ", using default: " + defaultValue);
      return defaultValue;
    }
  }
}
