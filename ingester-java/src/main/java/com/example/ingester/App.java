package com.example.ingester;

import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.core.type.TypeReference;

public class App {
  public static void main(String[] args) throws Exception {
    var mapper = new ObjectMapper();

    // 환경변수
    String kafkaBootstrap = env("KAFKA_BOOTSTRAP", "kafka:9092");
    String tradesTopic    = env("KAFKA_TOPIC_TRADES", "ticks.trades.krw");
    String quotesTopic    = env("KAFKA_TOPIC_QUOTES", "ticks.quotes.krw");
    String kisBaseUrl     = env("KIS_BASE_URL",    "https://openapi.koreainvestment.com:9443"); // 승인키 발급
    String kisWsUrl       = env("KIS_WS_URL",      "ws://ops.koreainvestment.com:21000");       // 실전 21000 / 모의 31000
    String dbBaseUrl      = env("DB_BASE_URL", "https://openapi.dbsec.co.kr:8443");
    String dbWsUrl        = env("DB_WS_URL", "wss://openapi.dbsec.co.kr:7070");
    String kisKeysPath    = env("KIS_KEYS_JSON",   "/run/secrets/kis_keys.json");
    String dbKeysPath     = env("DB_KEYS_JSON","/run/secrets/db_keys.json");
    int    kisSlotsPerSess   = Integer.parseInt(env("KIS_SLOTS_PER_SESSION", "40"));
    int    dbSlotsPerSess = Integer.parseInt(env("DB_SLOTS_PER_SESSION", "50"));
    int    fireEveryMs    = Integer.parseInt(env("PLAN_INTERVAL_MS",  "2500"));
    boolean withQuotes    = Boolean.parseBoolean(env("WITH_QUOTES", "true"));

    String kisSymbolsFile = env("KIS_SYMBOLS_FILE", "/run/secrets/kis.txt");
    String dbSymbolsFile = env("DB_SYMBOLS_FILE", "/run/secrets/db.txt");

    // 심볼 소스 (CSV)
    List<String> kisSymbols = Util.loadSymbols(kisSymbolsFile);
    List<String> dbSymbols = Util.loadSymbols(dbSymbolsFile);

     // ===== KIS keys & sessions =====
     // 키 로드
     List<KisApiKey> kisKeys = mapper.readValue(Files.readAllBytes(Path.of(kisKeysPath)),
                           new TypeReference<List<KisApiKey>>(){});
     // 세션 생성
     var kisSessions  = new ArrayList<KisSession>();
     for (var k : kisKeys ) {
       // ✔ 체결/호가 토픽을 각각 넘김
       kisSessions.add(new KisSession(kafkaBootstrap, tradesTopic, quotesTopic, kisBaseUrl, kisWsUrl, k));
     }

     // 연결
     kisSessions.forEach(KisSession::connect);

     var planner = new KisFixedPlanner(kisSlotsPerSess, kisSessions.size(), withQuotes, kisSymbols);
     var plan = planner.plan();

     // ✅ 1회 적용(세션 내부는 diff라서 중복 적용도 안전)
     for (int i = 0; i < kisSessions.size(); i++) {
       var target = plan.get(i);
       System.out.printf("[PLAN] session#%d assigns %d symbols (withQuotes=%s)%n",
           i, target.size(), withQuotes);
       kisSessions.get(i).applyPlan(target, withQuotes);
     }

    // ===== Db keys & sessions =====
    /*
    List<DbApiKey> dbKeys = mapper.readValue(
        Files.readAllBytes(Path.of(dbKeysPath)),
        new TypeReference<List<DbApiKey>>() {}
    );

    var dbSessions = new ArrayList<DbSession>();
    for (var k : dbKeys) {
      final Supplier<DbAuth.AccessToken> tokenSup = () -> DbAuth.getOrIssueToken(dbBaseUrl, k.appKey, k.appSecret);

      // 선택: 선발급 1회 (실패해도 앱은 진행)
      try { tokenSup.get(); } 
      catch (DbAuth.RateLimitedException r) { System.err.println("[DB] token prefetch rate-limited; will retry later"); }
      catch (Exception e) { System.err.println("[DB] token prefetch failed: " + e.getMessage()); }

      // 같은 키로 여러 세션 만들면 같은 tokenSup 주입 (DB증권은 세션 2개에 각각 50종목)
      dbSessions.add(new DbSession(kafkaBootstrap, tradesTopic, quotesTopic, dbBaseUrl, dbWsUrl, tokenSup));
      dbSessions.add(new DbSession(kafkaBootstrap, tradesTopic, quotesTopic, dbBaseUrl, dbWsUrl, tokenSup));
    }

    // ★ 6TPM(분당 6) 보호: 연결 사이에 약간 간격
    for (int i = 0; i < dbSessions.size(); i++) {
      if (i > 0) try { Thread.sleep(250); } catch (InterruptedException ignored) {}
      dbSessions.get(i).connect();
    }

    var dbPlanner = new DbFixedPlanner(dbSlotsPerSess, dbSessions.size(), dbSymbols);
    var dbPlan = dbPlanner.plan();

    for (int i = 0; i < dbSessions.size(); i++) {
      var target = dbPlan.get(i);
      System.out.printf("[Db PLAN] session#%d assigns %d symbols (withQuotes=%s)%n",
          i, target.size(), withQuotes);
      dbSessions.get(i).applyPlan(target, withQuotes);
    }
    */
    Thread.currentThread().join();
  }

  static String env(String k, String d){ var v=System.getenv(k); return v==null?d:v; }

  public static class KisApiKey {
    public String appKey;
    public String appSecret;
    public String custtype; // P / B
  }

  public static class DbApiKey {
    public String appKey;
    public String appSecret;
  }
}
