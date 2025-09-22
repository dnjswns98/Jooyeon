package com.jooyeon.market.ingester;

import com.fasterxml.jackson.databind.ObjectMapper;
import market.EnvelopeOuterClass.Envelope;
import market.EnvelopeOuterClass.EventType;
import market.EnvelopeOuterClass.Trade;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.*;
import java.net.http.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

public class KisSession implements WebSocket.Listener {
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");
  private static final ObjectMapper M = new ObjectMapper();

  private final KafkaProducer<String, byte[]> producer;
  private final String tradeTopic;
  private final String quoteTopic;
  private final String kisBaseUrl, kisWsUrl;
  private final String appKey, appSecret, custtype;
  private volatile WebSocket ws;
  private volatile String approvalKey = null;

  private final Set<String> subTrades = ConcurrentHashMap.newKeySet();
  private final Set<String> subQuotes = ConcurrentHashMap.newKeySet();
  private final Queue<String> wantSubs = new ConcurrentLinkedQueue<>(); // ?�래???�달 ?�기심�?

  private final Map<String, Long> lastWanted = new ConcurrentHashMap<>();
  private static final long IDLE_UNSUB_MS = 30_000; // 30�??�예
  private static final long COOLDOWN_MS   = 10_000; // 같�? ?�볼???�속 조작 쿨다??
  private final Map<String, Long> lastOpAt = new ConcurrentHashMap<>();
  private volatile List<String> lastTarget = Collections.emptyList();
  private volatile boolean lastWithQuotes = true;
  private volatile boolean fixedMode = true; // ??고정 구독 모드

  private static final String TR_TRADE     = "H0UNCNT0";
  private static final String TR_ORDERBOOK = "H0UNASP0";
  private static final String SEP_PIPE     = "\\|";
  private static final String SEP_CARET    = "\\^";
  private static final int    PIPE_LIMIT   = 4;   // payload 보존
  private static final int    KEEP_TRAIL   = -1; 

  // ?�시�??��?
  private static final int IDX_ASKP1        = 3;      // ASKP1..10
  private static final int IDX_BIDP1        = IDX_ASKP1 + 10;   // BIDP1..10
  private static final int IDX_ASKP_RSQN1   = IDX_BIDP1 + 10;   // ASKP_RSQN1..10
  private static final int IDX_BIDP_RSQN1   = IDX_ASKP_RSQN1 + 10; // BIDP_RSQN1..10
  private static final int BOOK_DEPTH       = 10;

  // ?�시�?체결가
  private static final int I_MKSC_SHRN_ISCD   = 0;   // 종목코드
  private static final int I_STCK_CNTG_HOUR   = 1;   // 체결?�간 HHMMSSmmm
  private static final int I_STCK_PRPR        = 2;   // ?�재가
  private static final int I_CNTG_VOL         = 12;  // 체결 거래??
  private static final int IDX_CCLD_DVSN     = 21;  // 체결구분 (1=매수(+), 5=매도(-), 3=?�전 ??

  // ?�시: 만료 관�?(?�요???�래?�에 ?�드 추�?)
  private volatile long approvalKeyExpiresAt = 0L; // epoch ms

  public KisSession(String kafkaBootstrap, String tradeTopic, String quoteTopic,
                    String kisBaseUrl, String kisWsUrl, com.jooyeon.market.MarketDataPlatformApplication.KisApiKey key) {
    this.producer = KafkaFactory.binaryProducer(kafkaBootstrap);
    this.tradeTopic = tradeTopic;
    this.quoteTopic = quoteTopic;
    this.kisBaseUrl = kisBaseUrl;
    this.kisWsUrl = kisWsUrl;
    this.appKey = key.appKey; 
    this.appSecret = key.appSecret; 
    this.custtype = key.custtype;
  }

  private void ensureApprovalKey() {
    long now = System.currentTimeMillis();
    if (approvalKey == null || now > approvalKeyExpiresAt - 10 * 60_000L) { // 만료 10�???갱신
      this.approvalKey = KisAuth.issueApprovalKey(kisBaseUrl, appKey, appSecret);
      this.approvalKeyExpiresAt = now + 24L * 60 * 60 * 1000; // 문서 ?�책??맞게 조정
    }
  }

  public void connect() {
    ensureApprovalKey();
    this.ws = HttpClient.newHttpClient().newWebSocketBuilder()
    .header("approval_key", approvalKey)
    .header("custtype", custtype)
    .header("tr_type", "1")
    .header("content-type", "utf-8")
    .buildAsync(URI.create(kisWsUrl), this).join();
  }

  private boolean cooledDown(String sym, long now) {
    long at = lastOpAt.getOrDefault(sym, 0L);
    return now - at >= COOLDOWN_MS;
  }

  private void stamp(String sym, long now) { lastOpAt.put(sym, now); }

  // ?�랜 ?�용 (diff 구독)
  public void applyPlan(List<String> symbols, boolean withQuotes) {
    // ?�하??집합 기억
    lastTarget     = List.copyOf(symbols);
    lastWithQuotes = withQuotes;

    long now = System.currentTimeMillis();
    var target = new HashSet<>(symbols);
    target.forEach(sym -> lastWanted.put(sym, now));

    // ???��?(체결): 고정모드�??�킵, ?�니�??�예 ???��?
    if (!fixedMode) {
      for (var sym : new ArrayList<>(subTrades)) {
        if (!target.contains(sym)
            && now - lastWanted.getOrDefault(sym, 0L) >= IDLE_UNSUB_MS
            && cooledDown(sym, now)) {
          unsubscribeTrade(sym);
          stamp(sym, now);
        }
      }
    }

    // ???��?(?��?): 고정모드�??�킵, ?�니�??�예 ???��?
    if (!fixedMode) {
      for (var sym : new ArrayList<>(subQuotes)) {
        boolean keep = withQuotes && target.contains(sym);
        if (!keep
            && now - lastWanted.getOrDefault(sym, 0L) >= IDLE_UNSUB_MS
            && cooledDown(sym, now)) {
          unsubscribeQuote(sym);
          stamp(sym, now);
        }
      }
    }

    // ???�규 구독(쿨다???�함) ??체결/?��?�?모두 ?�도???�에 ??번만 stamp
    for (var sym : target) {
      boolean didSomething = false;

      if (!subTrades.contains(sym) && cooledDown(sym, now)) {
        subscribeTrade(sym);
        didSomething = true;
      }
      if (withQuotes && !subQuotes.contains(sym) && cooledDown(sym, now)) {
        subscribeQuote(sym);
        didSomething = true;
      }

      // ??�??�나?�도 ?�도?�다�?마�?막에 ?�?�스?�프 찍기
      if (didSomething) {
        stamp(sym, now);
      }
    }
  }

  private void subscribeTrade(String symbol) {
    try {
      var obj = M.createObjectNode();
      var h = obj.putObject("header");
      h.put("approval_key", approvalKey);
      h.put("custtype", custtype);
      h.put("tr_type", "1");
      h.put("content-type", "utf-8");
      var b = obj.putObject("body").putObject("input");
      b.put("tr_id", TR_TRADE); // �?��주식 ?�시�?체결
      b.put("tr_key", symbol);
      ws.sendText(M.writeValueAsString(obj), true);
      subTrades.add(symbol);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void unsubscribeTrade(String symbol) {
    try {
      // KIS ?�플 ?�맷???�라 un-sub 명령 구성 (보통 tr_type=2 / tr_id ?�일)
      var obj = M.createObjectNode();
      var h = obj.putObject("header");
      h.put("approval_key", approvalKey);
      h.put("custtype", custtype);
      h.put("tr_type", "2"); // ?��?
      h.put("content-type", "utf-8");
      var b = obj.putObject("body").putObject("input");
      b.put("tr_id", TR_TRADE);
      b.put("tr_key", symbol);
      ws.sendText(M.writeValueAsString(obj), true);
      subTrades.remove(symbol);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void subscribeQuote(String symbol) {
    try {
      var obj = M.createObjectNode();
      var h = obj.putObject("header");
      h.put("approval_key", approvalKey);
      h.put("custtype", custtype);
      h.put("tr_type", "1");          // 구독
      h.put("content-type", "utf-8");
      var b = obj.putObject("body").putObject("input");
      b.put("tr_id", TR_ORDERBOOK);     // �?��주식 ?�시�??��?
      b.put("tr_key", symbol);        // 종목코드
      String payload = M.writeValueAsString(obj);
      System.out.println("[SUB][OB] " + payload);  // 구독 ?�이로드 로그
      ws.sendText(payload, true);
      // (?�하�? 별도 ?�으�?관�?
      subQuotes.add(symbol); 
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void unsubscribeQuote(String symbol) {
    try {
      var obj = M.createObjectNode();
      var h = obj.putObject("header");
      h.put("approval_key", approvalKey);
      h.put("custtype", custtype);
      h.put("tr_type", "2");          // ?��?
      h.put("content-type", "utf-8");
      var b = obj.putObject("body").putObject("input");
      b.put("tr_id", TR_ORDERBOOK);
      b.put("tr_key", symbol);
      ws.sendText(M.writeValueAsString(obj), true);
      subQuotes.remove(symbol);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  // === WebSocket Listener ===
  @Override public void onOpen(WebSocket webSocket) {
    webSocket.request(1);
  }

  @Override public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
    final String msg = data.toString();

    // 1) JSON?�면 ?�어/ACK�?보고 로그�??��?
    if (!msg.isEmpty() && (msg.charAt(0) == '{' || msg.charAt(0) == '[')) {
      System.out.println("[KIS-WS][CTRL] " + msg);
      webSocket.request(1);
      return null;
    }

    try {
      // payload ?�의 '^'�?보호?�려�??�이??split??limit???�야 ??
      final String[] parts = msg.split(SEP_PIPE, PIPE_LIMIT);
      if (parts.length < 4) return null;

      final String trId    = parts[1];
      final String payload = parts[3];

      if (TR_TRADE.equals(trId)) {
        handleTrade(payload, trId);
      } else if (TR_ORDERBOOK.equals(trId)) {
        handleQuote(payload, trId);
      }
    } catch (Throwable t) {
      t.printStackTrace(); // ?�요?�다�?로거�?교체
    } finally {
      webSocket.request(1);
    }
    return null;
  }

  private void handleTrade(String body, String trId) {
    // ?�의 �??�드???��??�야 ?�치가 ?�긋?��? ?�음
    final String[] c = body.split(SEP_CARET, KEEP_TRAIL);
    if (c.length < 4) return; // 방어

    final String symbol = c[I_MKSC_SHRN_ISCD];
    final long   ts     = Util.parseTodayTs(c[I_STCK_CNTG_HOUR]); // "HHMMSSmmm" ??epoch ms (KST)
    final long   price  = parseLongStrict(c[I_STCK_PRPR]);        // ?�수�?반올림해 ?�수??
    final long   vol    = parseLongStrict(c[I_CNTG_VOL]); // ???�수

    String side = mapSide(c[IDX_CCLD_DVSN]);

    String changePercent = addChangePrefix(c[3], c[5]);
    long change = parseLongStrict(c[4]);

    // if ("U".equals(side)) {
    //   TradeSide inferred = decideSide(symbol, price); // ?�전???�안???�수
    //   if (inferred == TradeSide.BUY)  side = "B";
    //   if (inferred == TradeSide.SELL) side = "S";
    // }

    Trade trade = Trade.newBuilder()
        .setSymbol(symbol).setTs(ts).setPrice(price).setVolume(vol).setSide(side).setChangePercent(changePercent).setChange(change).build();

    Envelope env = Envelope.newBuilder()
        .setSchemaVersion("1").setVendor("KIS").setTrId(trId).setType(EventType.TRADE).setTrade(trade).build();

    producer.send(new ProducerRecord<>(tradeTopic, symbol, env.toByteArray()),
      (md, ex) -> {
        if (ex != null) System.err.println("[KAFKA][TRADE][FAIL] " + ex);
      });
  }

  private final java.util.concurrent.atomic.AtomicLong obCount = new java.util.concurrent.atomic.AtomicLong();

  void handleQuote(String body, String trId) {
    final String[] c = body.split(SEP_CARET, KEEP_TRAIL);
    if (c.length < 3) { // 코드, ?�간, 최소 1?�드 가??
      System.out.println("[ORDERBOOK][DROP] too short len=" + c.length + " body=" + body);
      return;
    }

    long n = obCount.incrementAndGet();
    if ((n & 0x3FF) == 0) { // 1024개마???�플 출력
      System.out.println("[ORDERBOOK][IN] n=" + n + " first=" + c[0] + " len=" + c.length);
    }

    final String symbol = c[0];
    final long   ts     = Util.parseTodayTs(c[1]);

    // 가?�한 깊이 ?�출(?�덱??범위�?벗어?��? ?�도�?clamp)
    int depth = BOOK_DEPTH;
    depth = Math.min(depth, c.length - IDX_ASKP1);
    depth = Math.min(depth, c.length - IDX_BIDP1);
    depth = Math.min(depth, c.length - IDX_ASKP_RSQN1);
    depth = Math.min(depth, c.length - IDX_BIDP_RSQN1);
    if (depth <= 0) return;

    market.EnvelopeOuterClass.OrderBookL5.Builder ob =
        market.EnvelopeOuterClass.OrderBookL5.newBuilder()
            .setSymbol(symbol).setTs(ts).setIsSnapshot(true);

    // ??가�??�량 모두 ?�수 ?�싱, 1~depth까�? ?�전 반복
    for (int i = 0; i < depth; i++) {
      ob.addAsks(   parseLongStrict(c[IDX_ASKP1       + i]));
      ob.addAskSzs( parseLongStrict(c[IDX_ASKP_RSQN1  + i]));
      ob.addBids(   parseLongStrict(c[IDX_BIDP1       + i]));
      ob.addBidSzs( parseLongStrict(c[IDX_BIDP_RSQN1  + i]));
    }

    market.EnvelopeOuterClass.Envelope env =
        market.EnvelopeOuterClass.Envelope.newBuilder()
            .setSchemaVersion("1")
            .setVendor("KIS")
            .setTrId(trId)
            .setType(market.EnvelopeOuterClass.EventType.ORDERBOOK)
            .setOrderBookL5(ob.build())
            .build();

    producer.send(new ProducerRecord<>(quoteTopic, symbol, env.toByteArray()),
      (md, ex) -> {
        if (ex != null) System.err.println("[KAFKA][QUOTE][FAIL] " + ex);
      });
  }

  private static long parseLongStrict(String s) {
    if (s == null || s.isEmpty()) return 0L;
    try {
      if (s.indexOf('.') >= 0) {
        double d = Double.parseDouble(s);
        return Math.round(d);           // 가�??�량 무조�??�수 ?�책
      }
      return Long.parseLong(s);
    } catch (NumberFormatException e) {
      return 0L;
    }
  }

  private String addChangePrefix(String prdyVrssSign, String prdyCtrt) {
    if (prdyVrssSign.equals("1") || prdyVrssSign.equals("2")) {
      return "+".concat(prdyCtrt);
    } else {
      return prdyCtrt;
    }
  }

  // 체결구분 ??B/S/U
  private static String mapSide(String dv) {
    if (dv == null) return "U";
    switch (dv.trim()) {
      case "1": return "B"; // 매수(+)
      case "5": return "S"; // 매도(-)
      default:  return "U"; // ?�전(3) ??기�?
    }
  }

  @Override public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
    // ?�연�?백오??
    System.err.println("WS closed: " + status + " " + reason);
    CompletableFuture.runAsync(() -> reconnect());
    return null;
  }

  @Override public void onError(WebSocket ws, Throwable error) {
    error.printStackTrace();
    CompletableFuture.runAsync(this::reconnect);
  }

  private void reconnect() {
    int attempt = 0;
    while (true) {
      try {
        long backoff = Math.min(30_000L, (1L << Math.min(attempt, 6)) * 1000L); // 1s,2s,4s,8s,16s,32s cap 30s
        long jitter  = ThreadLocalRandom.current().nextLong(0, 300);            // 지??
        Thread.sleep(backoff + jitter);

        connect(); // WS ?�연�?

        // ???�겼??붙으�?"?�하??집합" ?�체�??�방???�신�?
        var target = lastTarget;
        var wq = lastWithQuotes;

        // ?��? ?�태 초기??
        subTrades.clear();
        subQuotes.clear();

        // ??�� 방�?: ?�간??간격 ?�고 ?�청
        for (var sym : target) {
          subscribeTrade(sym);
          if (wq) subscribeQuote(sym);
          try { Thread.sleep(15); } catch (InterruptedException ignored) {}
        }
        return; // ?�공?�면 루프 ?�출
      } catch (Exception e) {
        attempt++;
        e.printStackTrace();
        // ?�음 루프�?백오??증�?)
      }
    }
  }
}
