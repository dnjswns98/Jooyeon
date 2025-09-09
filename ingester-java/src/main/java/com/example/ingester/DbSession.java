package com.example.ingester;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import market.EnvelopeOuterClass.Envelope;
import market.EnvelopeOuterClass.EventType;
import market.EnvelopeOuterClass.Trade;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

public class DbSession implements WebSocket.Listener {

  private static final ObjectMapper M = new ObjectMapper();
  private static final int L = 10;                  // 호가 레벨
  private static final long REG_SEND_INTERVAL_MS = 70L; // 등록 프레임 간 간격

  // ===== deps =====
  private final KafkaProducer<String, byte[]> producer;
  private final String tradeTopic;
  private final String quoteTopic;

  // ===== endpoints =====
  private final String dbWsUrl, dbBaseUrl;

  // ===== token supplier (외부 주입) =====
  private final Supplier<DbAuth.AccessToken> tokenSupplier;

  // ===== ws =====
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private volatile WebSocket ws;
  private final AtomicBoolean opened = new AtomicBoolean(false);

  // ===== plan state =====
  private volatile List<String> lastTarget = List.of(); // 이 세션에 배정된 종목(최대 50)
  private volatile boolean lastWithQuotes = true;

  private static final class Book { long[] ask = new long[L], bid = new long[L], asksz = new long[L], bidsz = new long[L]; }
  private final Map<String, Book> books = new ConcurrentHashMap<>();

  public DbSession(String kafkaBootstrap,
                   String tradeTopic,
                   String quoteTopic,
                   String dbBaseUrl,
                   String dbWsUrl,
                   Supplier<DbAuth.AccessToken> tokenSupplier) {
    this.producer = KafkaFactory.binaryProducer(kafkaBootstrap);
    this.tradeTopic = tradeTopic;
    this.quoteTopic = quoteTopic;
    this.dbBaseUrl = dbBaseUrl;
    this.dbWsUrl = dbWsUrl;
    this.tokenSupplier = tokenSupplier;
  }

  // ========= lifecycle =========
  public void connect() {
    try {
      this.ws = http.newWebSocketBuilder()
          .buildAsync(URI.create(resolveWsUrl(dbWsUrl)), this)
          .join();
    } catch (Exception e) {
      e.printStackTrace();
      scheduleReconnect();
    }
  }

  public void applyPlan(List<String> symbols, boolean withQuotes) {
    this.lastTarget = List.copyOf(symbols);
    this.lastWithQuotes = withQuotes;
    if (opened.get()) sendAllRegs();
  }

  private void scheduleReconnect() {
    CompletableFuture.runAsync(() -> {
      try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
      try { connect(); } catch (Exception e) { e.printStackTrace(); }
    });
  }

  // ========= WS callbacks =========
  @Override public void onOpen(WebSocket webSocket) {
    this.ws = webSocket;
    opened.set(true);
    CompletableFuture.delayedExecutor(1000, TimeUnit.MILLISECONDS).execute(this::sendAllRegs);
    webSocket.request(1);
  }

  @Override public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
    try {
      final String s = data.toString();
      JsonNode root = M.readTree(s);
      JsonNode header = root.get("header");
      JsonNode body   = root.get("body");

      String trcd = header != null && header.hasNonNull("tr_cd") ? header.get("tr_cd").asText() : null;

      if (trcd == null || (!"S00".equalsIgnoreCase(trcd) && !"S01".equalsIgnoreCase(trcd))) {
        System.out.println("[DB-WS][RAW] " + s);
      }

      if ("S00".equalsIgnoreCase(trcd))      onTrade(body);
      else if ("S01".equalsIgnoreCase(trcd)) {
        if (header != null && "Y".equalsIgnoreCase(header.get("tr_cont").asText(""))) {
            System.out.println("[DB-WS][QUOTE][ACK] " + body.toString());
        } else {
            onQuote(body);
        }
      }
      else System.out.println("[DB-WS][CTRL] " + s);
    } catch (Exception e) {
      e.printStackTrace();
    } finally {
      webSocket.request(1);
    }
    return null;
  }

  @Override public void onError(WebSocket webSocket, Throwable error) {
    error.printStackTrace();
    scheduleReconnect();
  }

  @Override public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
    opened.set(false);
    scheduleReconnect();
    return null;
  }

  // ========= registration =========
  private void sendAllRegs() {
    if (ws == null || lastTarget.isEmpty()) return;


    final String tokenStr;
    try {
      // ★ 루프 밖 1회
      tokenStr = tokenSupplier.get().token;
    } catch (DbAuth.RateLimitedException rl) {
      System.err.println("[DB-WS] token rate-limited, retry later: " + rl.getMessage());
      // ★ 쿨다운 이후 재시도 (DbAuth가 알려주는 nextAllowedMillis 사용 권장)
      CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(this::sendAllRegs);
      return;
    } catch (Exception e) {
      System.err.println("[DB-WS] token fetch failed, retry later: " + e.getMessage());
      CompletableFuture.delayedExecutor(3, TimeUnit.SECONDS).execute(this::sendAllRegs);
      return;
    }

    // 체결 등록
    for (String sym : lastTarget) {
      sendRegWith(tokenStr, "S00", formatTrKey(sym));
      sleepSilently(REG_SEND_INTERVAL_MS);
    }
    // 호가 등록
    if (lastWithQuotes) {
      for (String sym : lastTarget) {
        sendRegWith(tokenStr, "S01", formatTrKey(sym));
        sleepSilently(REG_SEND_INTERVAL_MS);
      }
    }

    System.out.printf("[DB-WS] REG sent: S00 x%d, S01 x%d (symbols=%d)%n",
        lastTarget.size(), lastWithQuotes ? lastTarget.size() : 0, lastTarget.size());
  }

  private void sendRegWith(String token, String trcd, String trKey) {
    try {
      var root = M.createObjectNode();
      var h = root.putObject("header");
      h.put("token", token);
      h.put("tr_type", "1");
      var b = root.putObject("body");
      b.put("tr_cd", trcd);
      b.put("tr_key", trKey);

      String payload = root.toString();
      System.out.printf("[DB-WS][REG] tr_cd=%s tr_key=%s%n", trcd, trKey); // ★ 추가
      ws.sendText(payload, true);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }


  // ========= handlers =========
  private void onTrade(JsonNode body) {
    if (body == null) return;
    try {
      String code   = get(body, "ShrnIscd");      // "005930" or "U-005930"
      String ymd  = get(body, "BsopDate");       // yyyyMMdd
      String hms  = get(body, "StckCntghour");   // HHmmss
    
      long ts       = Util.parseBestEffort(ymd, hms);    

      long price = parseLong(z(get(body, "StckPrpr")));
      long vol   = parseLong(z(get(body, "CntgVol")));

      String clscode = z(get(body, "CntgClscode")); // "01"=매수, "02"=매도 (문서 기준)
      String side    = mapSideFromCntgClscode(clscode);

      Trade trade = Trade.newBuilder()
          .setSymbol(normalizeSymbol(code))
          .setTs(ts)
          .setPrice(price)
          .setVolume(vol)
          .setSide(side)
          .build();

      Envelope env = Envelope.newBuilder()
          .setSchemaVersion("1").setVendor("DBSEC").setTrId("S00")
          .setType(EventType.TRADE).setTrade(trade)
          .build();

      producer.send(new ProducerRecord<>(tradeTopic, null, env.toByteArray()));
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void onQuote(JsonNode body) {
    if (body == null) return;
    try {
      System.out.println("[DB-WS][QUOTE][BODY] " + body.toString());

      String code = z(pick(body, "ShrnIscd"));
      String hms  = pick(body, "BsopHour");

      System.out.printf("[DB-WS][QUOTE][PARSE] code=%s hms=%s%n", code, hms);

      if (code.isEmpty()) return;

      String symbol = normalizeSymbol(code);

      long ts = Util.parseBestEffort(null, hms);

      Book b = books.computeIfAbsent(symbol, k -> new Book());

      // 들어온 필드만 갱신 (없으면 유지)
      for (int i = 1; i <= L; i++) {
        String sAsk  = pick(body, "Askp"      + i);
        String sBid  = pick(body, "Bidp"      + i);
        String sAsz  = pick(body, "AskpRsqn"  + i);
        String sBsz  = pick(body, "BidpRsqn"  + i);

        if (sAsk != null)  b.ask [i-1] = parseLong(sAsk);
        if (sBid != null)  b.bid [i-1] = parseLong(sBid);
        if (sAsz != null)  b.asksz[i-1] = parseLong(sAsz);
        if (sBsz != null)  b.bidsz[i-1] = parseLong(sBsz);
      }

      var ob = market.EnvelopeOuterClass.OrderBookL5.newBuilder()
          .setSymbol(symbol).setTs(ts).setIsSnapshot(true);
      for (int i = 0; i < L; i++) {
        ob.addAsks(b.ask[i]); ob.addAskSzs(b.asksz[i]);
        ob.addBids(b.bid[i]); ob.addBidSzs(b.bidsz[i]);
      }

      Envelope env = Envelope.newBuilder()
          .setSchemaVersion("1").setVendor("DBSEC").setTrId("S01")
          .setType(EventType.ORDERBOOK).setOrderBookL5(ob.build())
          .build();

      producer.send(new ProducerRecord<>(quoteTopic, null, env.toByteArray()),
        (md, ex) -> {
          if (ex != null) System.err.println("[KAFKA][QUOTE][ERR] " + ex.getMessage());
          else System.out.printf("[KAFKA][QUOTE][OK] %s p=%d o=%d%n",
            quoteTopic, md.partition(), md.offset());
        });
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  // ========= helpers =========
  private static String resolveWsUrl(String raw) {
    if (raw.endsWith("/websocket")) return raw;
    if (raw.endsWith("/")) return raw + "websocket";
    return raw + "/websocket";
  }

  private static String formatTrKey(String symbol) {
    // DB: 시장 prefix + 공백 + 코드. 일반 주식은 "J " + 6자리
    String s = (symbol == null) ? "" : symbol.trim();
    if (s.isEmpty()) return s;
    if (s.startsWith("J ") || s.startsWith("E ") || s.startsWith("EN") ||
        s.startsWith("NJN-") || s.startsWith("UJ")) return s;
    return "J " + s;
  }

  private static String normalizeSymbol(String code) {
    if (code == null) return "";
    int i = code.lastIndexOf('-');  // "U-005930" → "005930"
    return (i >= 0 && i + 1 < code.length()) ? code.substring(i + 1) : code;
  }

  private static String get(JsonNode n, String k) {
    if (n == null) return null;
    JsonNode v = n.get(k);
    if (v != null && !v.isNull()) return v.asText();
    Iterator<String> it = n.fieldNames();
    while (it.hasNext()) {
      String f = it.next();
      if (f.equalsIgnoreCase(k)) {
        JsonNode vv = n.get(f);
        return (vv == null || vv.isNull()) ? null : vv.asText();
      }
    }
    return null;
  }

  private static String pick(JsonNode body, String key) {
    JsonNode v = body.get(key);
    if (v == null) v = body.get(Character.toLowerCase(key.charAt(0)) + key.substring(1));
    if (v == null) v = body.get(key.toLowerCase());        // ★ 전체 소문자 시도
    if (v == null) v = body.get(key.toUpperCase());        // ★ 전체 대문자 시도
    return (v == null || v.isNull()) ? null : v.asText();
  }

  private static long parseLong(String s) {
    if (s == null || s.isEmpty()) return 0L;
    s = s.trim();
    if (s.isEmpty()) return 0L;
    if (s.charAt(0) == '+' || s.charAt(0) == '-') s = s.substring(1);
    try { return (s.indexOf('.') >= 0) ? Math.round(Double.parseDouble(s)) : Long.parseLong(s); }
    catch (NumberFormatException e) { return 0L; }
  }

  private static String z(String s) { return (s == null) ? "" : s; }
  private static void sleepSilently(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) {} }

  /** DB 체결구분코드 → B/S/U */
  private static String mapSideFromCntgClscode(String raw) {
    if (raw == null) return "U";
    String s = raw.trim();
    if (s.equals("01") || s.equals("1") || s.equalsIgnoreCase("B") || s.equalsIgnoreCase("BUY")  || s.equals("+")) return "B";
    if (s.equals("02") || s.equals("2") || s.equalsIgnoreCase("S") || s.equalsIgnoreCase("SELL") || s.equals("-")) return "S";
    return "U";
  }
}
