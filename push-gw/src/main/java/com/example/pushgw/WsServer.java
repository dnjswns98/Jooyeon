package com.example.pushgw;

import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.ServerWebSocket;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class WsServer {
  record Sub(Set<String> tfs, boolean wantTicks, boolean wantOb) {}

  private static final String ALL = "*";
  
  private final Vertx vertx;
  private final int flushMs;
  private final RedisBus redis;

  // 클라이언트 상태
  private final Map<ServerWebSocket, Map<String,Sub>> subs = new ConcurrentHashMap<>();
  private final Map<ServerWebSocket, List<String>> outBuf = new ConcurrentHashMap<>();

  public WsServer(Vertx vertx, int port, int flushMs, RedisBus redis) {
    this.vertx = vertx; this.flushMs = flushMs; this.redis = redis;

    HttpServer http = vertx.createHttpServer();
    http.webSocketHandler(this::onWebSocket).listen(port);
    // 주기 flush 타이머
    vertx.setPeriodic(flushMs, tid -> flushAll());
  }

  private void onWebSocket(ServerWebSocket ws) {
    subs.put(ws, new ConcurrentHashMap<>());
    outBuf.put(ws, Collections.synchronizedList(new ArrayList<>()));

    ws.frameHandler(frame -> {
      if (!frame.isText()) return;
      var msg = frame.textData();
      var m = Jsons.parseMap(msg);
      var op = (String)m.getOrDefault("op", "");

      @SuppressWarnings("unchecked")
      Map<String,Object> streams = (Map<String,Object>) m.get("streams");
      if (streams != null) {
        // streams: { candles:[...], ticks:boolean, orderbook:boolean }
        m.putIfAbsent("timeframes", streams.getOrDefault("candles", List.of("1s","1m")));
        m.putIfAbsent("ticks", streams.getOrDefault("ticks", false));
        m.putIfAbsent("orderbook", streams.getOrDefault("orderbook", false));
      }

      switch (op) {
        case "ping" -> ws.writeTextMessage("{\"op\":\"pong\"}");
        case "subscribe" -> {
          String symbol = (String)m.get("symbol");
          @SuppressWarnings("unchecked")
          List<String> tfs = (List<String>) m.getOrDefault("timeframes", List.of("1s","1m"));
          boolean wantTicks = Boolean.parseBoolean(String.valueOf(m.getOrDefault("ticks", "false")));
          boolean wantOb    = Boolean.parseBoolean(String.valueOf(m.getOrDefault("orderbook","false")));
          subs.get(ws).put(symbol, new Sub(new HashSet<>(tfs), wantTicks, wantOb));

          // ✅ 와일드카드 구독은 스냅샷을 생략(폭탄 방지)
          if (!ALL.equals(symbol)) {
            sendSnapshots(ws, symbol, tfs, wantTicks, wantOb);
          }
        }
        case "unsubscribe" -> {
          String symbol = (String)m.get("symbol");
          subs.get(ws).remove(symbol);
        }
        default -> {}
      }
    });

    ws.closeHandler(v -> {
      subs.remove(ws);
      outBuf.remove(ws);
    });
  }

  private static final int SNAP_DEPTH = Integer.parseInt(
      System.getenv().getOrDefault("SNAP_DEPTH", "300") // 처음에 300개 정도
  );

  private void sendSnapshots(ServerWebSocket ws, String symbol, List<String> tfs, boolean ticks, boolean ob) {
    for (String tf : tfs) {
      // ✅ 1) 히스토리(N개, 과거→최신) 먼저
      var hist = redis.lastCandlesAsc(tf, symbol, SNAP_DEPTH);
      for (String json : hist) {
        enqueue(ws, json); // json 안에 type:"candle" 포함
      }
      // ✅ 2) 최신 1개 해시 (중복이어도 최신상태라 OK)
      var snap = redis.getCandle(tf, symbol);
      if (snap!=null && !snap.isEmpty()) enqueue(ws, Jsons.toJson(snap));
    }
    if (ticks) {
      var t = redis.getTick(symbol); // 이제 type:"tick" 포함
      if (t!=null && !t.isEmpty()) enqueue(ws, Jsons.toJson(t));
    }
    if (ob) {
      var obSnap = redis.hgetAll("ob:"+symbol); // type:"orderbook" 포함
      if (obSnap!=null && !obSnap.isEmpty()) enqueue(ws, Jsons.toJson(obSnap));
    }
  }

  // ✅ 캔들 브로드캐스트: 심볼 일치 OR 와일드카드('*') + TF 일치
  public void enqueueToSubscribers(String symbol, String tf, String json) {
    int hits = 0;
  for (var e : subs.entrySet()) {
    var map = e.getValue();
    Sub sSym = map.get(symbol);
    Sub sAll = map.get(ALL);
    boolean ok = (sSym != null && sSym.tfs().contains(tf))
              || (sAll != null && sAll.tfs().contains(tf));
    if (ok) { enqueue(e.getKey(), json); hits++; }
  }
  if (hits == 0) System.out.printf("[WS] drop candle %s %s (no subscribers)\n", symbol, tf);
  }

  // ✅ 틱 브로드캐스트: 심볼 일치 OR 와일드카드('*')
  public void enqueueToTickSubscribers(String symbol, String json) {
    int hits = 0;
    for (var e : subs.entrySet()) {
      var map = e.getValue();
      Sub sSym = map.get(symbol);
      Sub sAll = map.get(ALL);
      boolean ok = (sSym != null && sSym.wantTicks()) || (sAll != null && sAll.wantTicks());
      if (ok) { enqueue(e.getKey(), json); hits++; }
    }
    if (hits == 0) System.out.printf("[WS] drop tick %s (no subscribers)\n", symbol);
  }

  // ✅ 호가 브로드캐스트: 심볼 일치 OR 와일드카드('*')
  public void enqueueToOrderBookSubscribers(String symbol, String json){
    subs.forEach((ws, map)->{
      Sub sSym = map.get(symbol);
      Sub sAll = map.get(ALL);

      boolean ok = (sSym != null && sSym.wantOb())
                || (sAll != null && sAll.wantOb());

      if (ok) enqueue(ws, json);
    });
  }

  private void enqueue(ServerWebSocket ws, String json) {
    var buf = outBuf.get(ws);
    if (buf!=null) buf.add(json);
  }

  private void flushAll() {
    outBuf.forEach((ws, buf) -> {
      if (buf.isEmpty()) return;
      // Nagle 유사 coalescing: 배열로 묶어 1프레임 전송
      String batch = "[" + buf.stream().collect(Collectors.joining(",")) + "]";
      buf.clear();
      ws.writeTextMessage(batch);
    });
  }
}
