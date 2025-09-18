package com.example.ingester;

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
  private final Queue<String> wantSubs = new ConcurrentLinkedQueue<>(); // 플래너 전달 대기심볼

  private final Map<String, Long> lastWanted = new ConcurrentHashMap<>();
  private static final long IDLE_UNSUB_MS = 30_000; // 30초 유예
  private static final long COOLDOWN_MS   = 10_000; // 같은 심볼에 연속 조작 쿨다운
  private final Map<String, Long> lastOpAt = new ConcurrentHashMap<>();
  private volatile List<String> lastTarget = Collections.emptyList();
  private volatile boolean lastWithQuotes = true;
  private volatile boolean fixedMode = true; // ← 고정 구독 모드

  private static final String TR_TRADE     = "H0UNCNT0";
  private static final String TR_ORDERBOOK = "H0UNASP0";
  private static final String SEP_PIPE     = "\\|";
  private static final String SEP_CARET    = "\\^";
  private static final int    PIPE_LIMIT   = 4;   // payload 보존
  private static final int    KEEP_TRAIL   = -1; 

  // 실시간 호가
  private static final int IDX_ASKP1        = 3;      // ASKP1..10
  private static final int IDX_BIDP1        = IDX_ASKP1 + 10;   // BIDP1..10
  private static final int IDX_ASKP_RSQN1   = IDX_BIDP1 + 10;   // ASKP_RSQN1..10
  private static final int IDX_BIDP_RSQN1   = IDX_ASKP_RSQN1 + 10; // BIDP_RSQN1..10
  private static final int BOOK_DEPTH       = 10;

  // 실시간 체결가
  private static final int I_MKSC_SHRN_ISCD   = 0;   // 종목코드
  private static final int I_STCK_CNTG_HOUR   = 1;   // 체결시간 HHMMSSmmm
  private static final int I_STCK_PRPR        = 2;   // 현재가
  private static final int I_CNTG_VOL         = 12;  // 체결 거래량
  private static final int IDX_CCLD_DVSN     = 21;  // 체결구분 (1=매수(+), 5=매도(-), 3=장전 등)

  // 예시: 만료 관리 (필요시 클래스에 필드 추가)
  private volatile long approvalKeyExpiresAt = 0L; // epoch ms

  public KisSession(String kafkaBootstrap, String tradeTopic, String quoteTopic,
                    String kisBaseUrl, String kisWsUrl, App.KisApiKey key) {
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
    if (approvalKey == null || now > approvalKeyExpiresAt - 10 * 60_000L) { // 만료 10분 전 갱신
      this.approvalKey = KisAuth.issueApprovalKey(kisBaseUrl, appKey, appSecret);
      this.approvalKeyExpiresAt = now + 24L * 60 * 60 * 1000; // 문서 정책에 맞게 조정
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

  // 플랜 적용 (diff 구독)
  public void applyPlan(List<String> symbols, boolean withQuotes) {
    // 원하는 집합 기억
    lastTarget     = List.copyOf(symbols);
    lastWithQuotes = withQuotes;

    long now = System.currentTimeMillis();
    var target = new HashSet<>(symbols);
    target.forEach(sym -> lastWanted.put(sym, now));

    // ✅ 해지(체결): 고정모드면 스킵, 아니면 유예 후 해지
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

    // ✅ 해지(호가): 고정모드면 스킵, 아니면 유예 후 해지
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

    // ✅ 신규 구독(쿨다운 포함) — 체결/호가를 모두 시도한 뒤에 한 번만 stamp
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

      // 둘 중 하나라도 시도했다면 마지막에 타임스탬프 찍기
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
      b.put("tr_id", TR_TRADE); // 국내주식 실시간 체결
      b.put("tr_key", symbol);
      ws.sendText(M.writeValueAsString(obj), true);
      subTrades.add(symbol);
    } catch (Exception e) {
      e.printStackTrace();
    }
  }

  private void unsubscribeTrade(String symbol) {
    try {
      // KIS 샘플 포맷에 따라 un-sub 명령 구성 (보통 tr_type=2 / tr_id 동일)
      var obj = M.createObjectNode();
      var h = obj.putObject("header");
      h.put("approval_key", approvalKey);
      h.put("custtype", custtype);
      h.put("tr_type", "2"); // 해지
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
      b.put("tr_id", TR_ORDERBOOK);     // 국내주식 실시간 호가
      b.put("tr_key", symbol);        // 종목코드
      String payload = M.writeValueAsString(obj);
      System.out.println("[SUB][OB] " + payload);  // 구독 페이로드 로그
      ws.sendText(payload, true);
      // (원하면) 별도 셋으로 관리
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
      h.put("tr_type", "2");          // 해지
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

    // 1) JSON이면 제어/ACK로 보고 로그만 남김
    if (!msg.isEmpty() && (msg.charAt(0) == '{' || msg.charAt(0) == '[')) {
      System.out.println("[KIS-WS][CTRL] " + msg);
      webSocket.request(1);
      return null;
    }

    try {
      // payload 안의 '^'를 보호하려면 파이프 split에 limit을 둬야 함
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
      t.printStackTrace(); // 필요하다면 로거로 교체
    } finally {
      webSocket.request(1);
    }
    return null;
  }

  private void handleTrade(String body, String trId) {
    // 끝의 빈 필드도 유지해야 위치가 어긋나지 않음
    final String[] c = body.split(SEP_CARET, KEEP_TRAIL);
    if (c.length < 4) return; // 방어

    final String symbol = c[I_MKSC_SHRN_ISCD];
    final long   ts     = Util.parseTodayTs(c[I_STCK_CNTG_HOUR]); // "HHMMSSmmm" → epoch ms (KST)
    final long   price  = parseLongStrict(c[I_STCK_PRPR]);        // 실수면 반올림해 정수화
    final long   vol    = parseLongStrict(c[I_CNTG_VOL]); // ✅ 정수

    String side = mapSide(c[IDX_CCLD_DVSN]);

    String changePercent = addChangePrefix(c[3], c[5]);
    long change = parseLongStrict(c[4]);

    // if ("U".equals(side)) {
    //   TradeSide inferred = decideSide(symbol, price); // 이전에 제안한 함수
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
    if (c.length < 3) { // 코드, 시간, 최소 1필드 가정
      System.out.println("[ORDERBOOK][DROP] too short len=" + c.length + " body=" + body);
      return;
    }

    long n = obCount.incrementAndGet();
    if ((n & 0x3FF) == 0) { // 1024개마다 샘플 출력
      System.out.println("[ORDERBOOK][IN] n=" + n + " first=" + c[0] + " len=" + c.length);
    }

    final String symbol = c[0];
    final long   ts     = Util.parseTodayTs(c[1]);

    // 가용한 깊이 산출(인덱스 범위를 벗어나지 않도록 clamp)
    int depth = BOOK_DEPTH;
    depth = Math.min(depth, c.length - IDX_ASKP1);
    depth = Math.min(depth, c.length - IDX_BIDP1);
    depth = Math.min(depth, c.length - IDX_ASKP_RSQN1);
    depth = Math.min(depth, c.length - IDX_BIDP_RSQN1);
    if (depth <= 0) return;

    market.EnvelopeOuterClass.OrderBookL5.Builder ob =
        market.EnvelopeOuterClass.OrderBookL5.newBuilder()
            .setSymbol(symbol).setTs(ts).setIsSnapshot(true);

    // ✅ 가격/수량 모두 정수 파싱, 1~depth까지 안전 반복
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
        return Math.round(d);           // 가격/수량 무조건 정수 정책
      }
      return Long.parseLong(s);
    } catch (NumberFormatException e) {
      return 0L;
    }
  }

  private String addChangePrefix(String prdyVrssSign, String prdyCtrt) {
    if (prdyVrssSign.equals("1") || prdyVrssSign.equals("2")) {
      return "+".concat(prdyCtrt);
    } else if (prdyVrssSign.equals("4") || prdyVrssSign.equals("5")) {
      return "-".concat(prdyCtrt);
    } else {
      return prdyCtrt;
    }
  }

  // 체결구분 → B/S/U
  private static String mapSide(String dv) {
    if (dv == null) return "U";
    switch (dv.trim()) {
      case "1": return "B"; // 매수(+)
      case "5": return "S"; // 매도(-)
      default:  return "U"; // 장전(3) 등 기타
    }
  }

  @Override public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
    // 재연결 백오프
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
        long jitter  = ThreadLocalRandom.current().nextLong(0, 300);            // 지터
        Thread.sleep(backoff + jitter);

        connect(); // WS 재연결

        // ✅ 끊겼다 붙으면 "원하는 집합" 전체를 한방에 재신청
        var target = lastTarget;
        var wq = lastWithQuotes;

        // 내부 상태 초기화
        subTrades.clear();
        subQuotes.clear();

        // 폭주 방지: 약간의 간격 두고 신청
        for (var sym : target) {
          subscribeTrade(sym);
          if (wq) subscribeQuote(sym);
          try { Thread.sleep(15); } catch (InterruptedException ignored) {}
        }
        return; // 성공하면 루프 탈출
      } catch (Exception e) {
        attempt++;
        e.printStackTrace();
        // 다음 루프로(백오프 증가)
      }
    }
  }
}
