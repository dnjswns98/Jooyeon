package com.jooyeon.market.ingester;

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
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public class DbSession implements WebSocket.Listener {

  private static final ObjectMapper M = new ObjectMapper();
  private static final int L = 10;                  // Quote levels
  private static final long REG_SEND_INTERVAL_MS = 200L; // Registration frame interval (150ms -> 200ms로 증가)

  // ===== deps =====
  private final KafkaProducer<String, byte[]> producer;
  private final String tradeTopic;
  private final String quoteTopic;

  // ===== endpoints =====
  private final String dbWsUrl;

  // ===== token supplier (external injection) =====
  private final Supplier<DbAuth.AccessToken> tokenSupplier;

  // ===== session id =====
  private final int sessionId;

  // ===== ws =====
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private volatile WebSocket ws;
  private final AtomicBoolean opened = new AtomicBoolean(false);
  private final AtomicBoolean subscribing = new AtomicBoolean(false); // 구독 진행 중 플래그
  private final AtomicBoolean reconnectScheduled = new AtomicBoolean(false); // 재연결 스케줄링 중 플래그
  private final AtomicBoolean subscriptionCompleted = new AtomicBoolean(false); // 구독 완료 플래그

  // ===== plan state =====
  private volatile List<String> lastTarget = List.of(); // Session assigned symbols (max 50)
  private volatile boolean lastWithQuotes = true;

  private static final class Book { long[] ask = new long[L], bid = new long[L], asksz = new long[L], bidsz = new long[L]; }
  private final Map<String, Book> books = new ConcurrentHashMap<>();

  private final Set<String> regTrades = ConcurrentHashMap.newKeySet();
  private final Set<String> regQuotes = ConcurrentHashMap.newKeySet();
  
  // 메시지 수신 카운터 (디버깅용)
  private final AtomicLong tradeCount = new AtomicLong(0);
  private final AtomicLong quoteCount = new AtomicLong(0);

  public DbSession(int sessionId,
                   String kafkaBootstrap,
                   String tradeTopic,
                   String quoteTopic,
                   String dbWsUrl,
                   Supplier<DbAuth.AccessToken> tokenSupplier) {
    this.sessionId = sessionId;
    this.producer = KafkaFactory.binaryProducer(kafkaBootstrap);
    this.tradeTopic = tradeTopic;
    this.quoteTopic = quoteTopic;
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
      System.err.println("[DB-INGESTER][session#" + sessionId + "][CONNECT][ERROR] " + e.getMessage());
      scheduleReconnect();
    }
  }

  public void applyPlan(List<String> symbols, boolean withQuotes) {
    this.lastTarget = List.copyOf(symbols);
    this.lastWithQuotes = withQuotes;
    System.out.println("[DB-INGESTER][session#" + sessionId + "][APPLY-PLAN] 구독할 종목 수: " + symbols.size() + ", 종목 목록: " + symbols);
    System.out.println("[DB-INGESTER][session#" + sessionId + "][APPLY-PLAN] WebSocket 상태: opened=" + opened.get() + ", ws=" + (ws != null ? "OK" : "NULL"));
    if (opened.get()) {
      System.out.println("[DB-INGESTER][session#" + sessionId + "][APPLY-PLAN] WebSocket이 이미 열려있음, 즉시 구독 시작");
      sendAllRegs();
    } else {
      System.out.println("[DB-INGESTER][session#" + sessionId + "][APPLY-PLAN] WebSocket이 닫혀있음, 재연결 시도");
      // WebSocket이 닫혀있으면 재연결 시도
      if (ws == null || !opened.get()) {
        connect();
      }
    }
  }

  private void scheduleReconnect() {
    // 이미 재연결이 스케줄링되어 있으면 스킵
    if (!reconnectScheduled.compareAndSet(false, true)) {
      return;
    }
    
    // 제약사항: 웹소켓 연결 6TPM (1분당 6건) = 최소 10초 간격
    CompletableFuture.runAsync(() -> {
      try { Thread.sleep(10000); } catch (InterruptedException ignored) {} // 재연결 딜레이: 10초 (6TPM 제한 준수)
      reconnectScheduled.set(false);
      // 이미 연결되어 있으면 재연결하지 않음
      if (!opened.get()) {
        System.out.println("[DB-INGESTER][session#" + sessionId + "][RECONNECT] 10초 후 재연결 시도 (6TPM 제한 준수)");
        try { connect(); } catch (Exception e) { }
      }
    });
  }

  // ========= WS callbacks =========
  @Override public void onOpen(WebSocket webSocket) {
    this.ws = webSocket;
    opened.set(true);
    reconnectScheduled.set(false); // 재연결 완료
    
    // 재연결 시 구독 상태 초기화 (재연결이므로 이전 구독은 무효화됨)
    boolean wasSubscribed = subscriptionCompleted.get();
    regTrades.clear();
    regQuotes.clear();
    subscribing.set(false); // 재연결 시 플래그 리셋 (이전 구독이 끊어졌으므로)
    subscriptionCompleted.set(false); // 재연결 시 구독 완료 플래그 리셋
    
    System.out.println("[DB-INGESTER][session#" + sessionId + "][WS][OPEN] WebSocket 연결됨 (lastTarget.size()=" + lastTarget.size() + ", wasSubscribed=" + wasSubscribed + ")");
    if (lastTarget.size() > 0) {
      // 제약사항: Websocket Connect 후, 10초 이내에 Send를 하지 않을 시 Connect가 해제됨
      // 첫 번째 구독 요청을 즉시 보내기 위해 딜레이를 최소화 (500ms)
      long delay = wasSubscribed ? 500 : 500; // 재연결/처음 모두 500ms로 통일 (10초 제약 준수)
      System.out.println("[DB-INGESTER][session#" + sessionId + "][WS][OPEN] 구독 예정 종목 목록: " + lastTarget + ", " + (delay/1000.0) + "초 후 구독 시작 (10초 제약 준수)");
      CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS).execute(this::sendAllRegs);
    } else {
      System.out.println("[DB-INGESTER][session#" + sessionId + "][WS][OPEN] ⚠️ lastTarget이 비어있음. applyPlan() 호출 시 구독 시작됨");
    }
    webSocket.request(1);
  }

  @Override public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
    try {
      final String s = data.toString();
      JsonNode root = M.readTree(s);
      JsonNode header = root.get("header");
      JsonNode body   = root.get("body");

      String trcd   = header != null && header.hasNonNull("tr_cd") ? header.get("tr_cd").asText() : null;
      String rspCd  = header != null && header.hasNonNull("rsp_cd") ? header.get("rsp_cd").asText() : null;
      String rspMsg = header != null && header.hasNonNull("rsp_msg") ? header.get("rsp_msg").asText() : null;
      
      // 에러 응답 처리 (예: 세션 수 초과 등)
      if (rspCd != null && !rspCd.equals("00000") && !rspCd.equals("0")) {
        System.err.println("[DB-INGESTER][session#" + sessionId + "][ERROR] 서버 에러 응답: rsp_cd=" + rspCd + ", rsp_msg=" + rspMsg + ", trcd=" + trcd);
        // 세션 수 초과 에러인 경우 재연결하지 않도록 플래그 설정
        if ("10011".equals(rspCd)) {
          System.err.println("[DB-INGESTER][session#" + sessionId + "][ERROR] ⚠️ 계좌별 허용 세션 수 초과! 이 세션은 사용할 수 없습니다.");
          subscriptionCompleted.set(true); // 재연결 방지
          return null;
        }
      }

      if ("S00".equalsIgnoreCase(trcd)) {
        // 구독 ACK 체크: body가 null이거나 tr_key만 있고 실제 trade 데이터가 없으면 ACK
        boolean isAck = body == null || (
            (body.has("tr_key") || body.has("TR_KEY") || body.has("Tr_Key"))
            && !body.has("ShrnIscd") && !body.has("shrnIscd")
        );

        if (!isAck) {
          onTrade(body);
        }
      } else if ("S01".equalsIgnoreCase(trcd)) {
        boolean isAck =
          body != null && (
              body.has("tr_key") || body.has("TR_KEY") || body.has("Tr_Key")
          );

        if (!isAck) {
          onQuote(body);
        }
      }
      else {
        // CTRL 등 기타 메시지는 무시
      }
    } catch (Exception e) {
      System.err.println("[DB-INGESTER][session#" + sessionId + "][ON-TEXT][ERROR] 메시지 처리 실패: " + e.getMessage());
      e.printStackTrace();
    } finally {
      webSocket.request(1);
    }
    return null;
  }

  @Override public void onError(WebSocket webSocket, Throwable error) {
    System.err.println("[DB-INGESTER][session#" + sessionId + "][WS][ERROR] " + error.getMessage());
    if (error != null) {
      error.printStackTrace();
    }
    opened.set(false);
    unsubscribeAllSafely();
    scheduleReconnect();
  }

  @Override public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
    System.out.println("[DB-INGESTER][session#" + sessionId + "][WS][CLOSE] statusCode=" + statusCode + ", reason=" + reason + ", lastTarget.size()=" + lastTarget.size() + ", subscriptionCompleted=" + subscriptionCompleted.get());
    opened.set(false);
    unsubscribeAllSafely();
    // 구독이 완료되었고 정상 종료(statusCode=1000)인 경우 재연결하지 않음
    // 서버가 의도적으로 연결을 끊은 경우이므로 재연결해도 또 끊길 가능성이 높음
    if (statusCode == 1000 && subscriptionCompleted.get()) {
      System.out.println("[DB-INGESTER][session#" + sessionId + "][WS][CLOSE] 구독 완료 후 정상 종료이므로 재연결하지 않음");
      return null;
    }
    // lastTarget이 있으면 재연결 시도 (구독할 종목이 있으므로)
    if (!lastTarget.isEmpty()) {
      scheduleReconnect();
    } else {
      System.out.println("[DB-INGESTER][session#" + sessionId + "][WS][CLOSE] 구독할 종목이 없으므로 재연결하지 않음 (applyPlan() 호출 시 재연결됨)");
    }
    return null;
  }

  // ========= registration =========
  private void sendAllRegs() {
    if (ws == null || lastTarget.isEmpty()) {
      return;
    }

    // 이미 구독이 진행 중이면 스킵
    if (!subscribing.compareAndSet(false, true)) {
      return;
    }

    // 이미 모든 종목이 구독되어 있으면 스킵 (재연결이 아닌 경우)
    if (regTrades.size() == lastTarget.size() && 
        (!lastWithQuotes || regQuotes.size() == lastTarget.size())) {
      subscribing.set(false);
      return;
    }

    System.out.println("[DB-INGESTER][session#" + sessionId + "][SEND-REGS] 시작: 구독할 종목 수=" + lastTarget.size());

    final String tokenStr;
    try {
      // ??루프 �?1??
      tokenStr = tokenSupplier.get().token;
    } catch (DbAuth.RateLimitedException rl) {
      // 로그 삭제: rate-limited 메시지 제거
      // ??쿨다???�후 ?�시??(DbAuth가 ?�려주는 nextAllowedMillis ?�용 권장)
      subscribing.set(false); // 플래그 리셋 후 재시도
      CompletableFuture.delayedExecutor(5, TimeUnit.SECONDS).execute(this::sendAllRegs);
      return;
    } catch (Exception e) {
      // 로그 삭제: token fetch 실패 메시지 제거
      subscribing.set(false); // 플래그 리셋 후 재시도
      CompletableFuture.delayedExecutor(3, TimeUnit.SECONDS).execute(this::sendAllRegs);
      return;
    }

    try {
      // 구독 시작 전 상태 초기화 (재연결 시 중복 방지)
      regTrades.clear();
      regQuotes.clear();
      
      int regCount = 0;
      int tradesCount = 0;
      int quotesCount = 0;
      for (String sym : lastTarget) {
        String key = formatTrKey(sym);

        sendRegWith(tokenStr, "S00", key);
        regTrades.add(sym);
        regCount++;
        tradesCount++;
        if (lastWithQuotes) {
          sleepSilently(REG_SEND_INTERVAL_MS);
          sendRegWith(tokenStr, "S01", key);
          regQuotes.add(sym);
          quotesCount++;
        }
        sleepSilently(REG_SEND_INTERVAL_MS);
      }
      System.out.println("[DB-INGESTER][session#" + sessionId + "][SEND-REGS] 완료: 총 " + regCount + "개 종목 구독 요청 (Trades: " + tradesCount + ", Quotes: " + quotesCount + ")");
      subscriptionCompleted.set(true); // 구독 완료 플래그 설정
      System.out.println("[DB-INGESTER][session#" + sessionId + "][SEND-REGS] ✅ 구독 완료: 모든 종목 구독 요청 완료");
    } finally {
      // 구독 완료 후 플래그 리셋
      subscribing.set(false);
    }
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
      ws.sendText(payload, true);
    } catch (Exception e) {
      System.err.println("[DB-INGESTER][session#" + sessionId + "][SUB][ERROR] " + trcd + " " + trKey + " - " + e.getMessage());
    }
  }

  private void unsubscribeAllSafely() {
    if (ws == null) return;
    final List<String> snapshot = new ArrayList<>(lastTarget);
    for (String sym : snapshot) {
      String key = formatTrKey(sym);
      // S00 체결 해제
      sendUnreg("S00", key);
      sleepSilently(80);
      if (lastWithQuotes) {
        // S01 호가 해제
        sendUnreg("S01", key);
        sleepSilently(80);
      }
    }
    regTrades.clear();
    regQuotes.clear();
  }

  private void sendUnreg(String trcd, String trKey) {
    try {
      var root = M.createObjectNode();
      var h = root.putObject("header");
      h.put("token", tokenSupplier.get().token);
      h.put("tr_type", "2");
      var b = root.putObject("body");
      b.put("tr_cd", trcd);
      b.put("tr_key", trKey);
      ws.sendText(root.toString(), true);
    } catch (Exception e) {
      System.err.println("[DB-INGESTER][session#" + sessionId + "][UNSUB][ERROR] " + trcd + " " + trKey + " - " + e.getMessage());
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

      String clscode = z(get(body, "CntgClscode")); // "01"=매수, "02"=매도 (문서 기�?)
      String side    = mapSideFromCntgClscode(clscode);

      String symbol  = normalizeSymbol(code);

      String prdyVrssSign = changeSign(get(body, "PrdyVrsssign"));
      long change = parseLong(get(body, "PrdyVrss"));
      String changePercent = addChangePrefix(get(body, "PrdyVrsssign"), get(body, "PrdyCtrt"));

      long acmlVol = parseLong(get(body, "AcmlVol"));
      long acmlTrPbmn = parseLong(get(body, "AcmlTrpbmn"));

      String cttr = get(body, "rltv");

      if (symbol == null || symbol.isEmpty()) {
        System.err.println("[DB-INGESTER][session#" + sessionId + "][TRADE][SKIP] empty symbol, body=" + body.toString());
        return;
      }

      Trade trade = Trade.newBuilder()
          .setSymbol(symbol)
          .setTs(ts)
          .setPrice(price)
          .setVolume(vol)
          .setSide(side)
          .setPrdyVrssSign(prdyVrssSign)
          .setChange(change)
          .setChangePercent(changePercent)
          .setAcmlVol(acmlVol)
          .setAcmlTrPbmn(acmlTrPbmn)
          .setCttr(cttr)
          .build();

      Envelope env = Envelope.newBuilder()
          .setSchemaVersion("1").setVendor("DBSEC").setTrId("S00")
          .setType(EventType.TRADE).setTrade(trade)
          .build();

      tradeCount.incrementAndGet();
      
      producer.send(new ProducerRecord<>(tradeTopic, symbol, env.toByteArray()),
        (metadata, exception) -> {
          if (exception != null) {
            System.err.println("[DB-INGESTER][session#" + sessionId + "][KAFKA][TRADE][ERROR] " + symbol + " 전송 실패: " + exception.getMessage());
          }
        });
    } catch (Exception e) {
      System.err.println("[DB-INGESTER][session#" + sessionId + "][ON-TRADE][ERROR] " + e.getMessage());
      e.printStackTrace();
    }
  }

  private void onQuote(JsonNode body) {
    if (body == null) return;
    try {
      // 로그 삭제: QUOTE BODY 전체 출력 제거

      String code = z(pick(body, "ShrnIscd"));
      String hms  = pick(body, "BsopHour");

      // 로그 삭제: QUOTE 파싱 로그 제거

      if (code.isEmpty()) return;

      String symbol = normalizeSymbol(code);

      if (symbol == null || symbol.isEmpty()) {
        System.err.println("[DB-INGESTER][session#" + sessionId + "][QUOTE][SKIP] empty symbol, body=" + body.toString());
        return;
      }

      long ts = Util.parseBestEffort(null, hms);

      Book b = books.computeIfAbsent(symbol, k -> new Book());

      // ?어??드?갱신 (?으??)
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

      quoteCount.incrementAndGet();
      
      producer.send(new ProducerRecord<>(quoteTopic, symbol, env.toByteArray()),
        (metadata, exception) -> {
          if (exception != null) {
            System.err.println("[DB-INGESTER][session#" + sessionId + "][KAFKA][QUOTE][ERROR] " + symbol + " 전송 실패: " + exception.getMessage());
          }
        });
    } catch (Exception e) {
      System.err.println("[DB-INGESTER][session#" + sessionId + "][ON-QUOTE][ERROR] " + e.getMessage());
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
    String s = (symbol == null) ? "" : symbol.trim();
    if (s.isEmpty()) return s;
    if (s.startsWith("UJU-")) return s;
    return "UJU-" + s;
  }

  private static String normalizeSymbol(String code) {
    if (code == null) return "";
    int i = code.lastIndexOf('-');  // "U-005930" ??"005930"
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
    if (v == null) v = body.get(key.toLowerCase());        // ???�체 ?�문???�도
    if (v == null) v = body.get(key.toUpperCase());        // ???�체 ?�문자 ?�도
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

  /** DB 체결구분코드 ??B/S/U */
  private static String mapSideFromCntgClscode(String raw) {
    if (raw == null) return "U";
    String s = raw.trim();
    if (s.equals("2")) return "B";
    if (s.equals("1")) return "S";
    return "U";
  }

  
  private String addChangePrefix(String prdyVrssSign, String prdyCtrt) {
    if (prdyVrssSign == null || prdyCtrt == null) {
      return (prdyCtrt != null) ? prdyCtrt : "";
    }
    if (prdyVrssSign.equals("1") || prdyVrssSign.equals("2")) {
      return "+".concat(prdyCtrt);
    } else {
      return prdyCtrt;
    }
  }

  private String changeSign(String prdyVrssSign) {
    if (prdyVrssSign == null || prdyVrssSign.isEmpty()) {
      return "=";
    }
    if (prdyVrssSign.equals("1") || prdyVrssSign.equals("2")) {
      return "+";
    } else if (prdyVrssSign.equals("4") || prdyVrssSign.equals("5")) {
      return "-";
    } else {
      return "=";
    }
  }
}
