package com.example.pushgw;

import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.ServerWebSocket;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class WsServer {
  record Sub(Set<String> tfs, boolean wantTicks, boolean wantOb) {}
  private static final String ALL = "*";

  private final Vertx vertx;
  private final int flushMs;
  private final RedisBus redis;

  private final Map<ServerWebSocket, Map<String,Sub>> subs = new ConcurrentHashMap<>();
  private final Map<ServerWebSocket, ConcurrentLinkedQueue<String>> outBuf = new ConcurrentHashMap<>();

  private static final int SNAP_DEPTH = Integer.parseInt(
      System.getenv().getOrDefault("SNAP_DEPTH", "300")
  );

  // ★ 드립 속도 제어: 기본 25ms마다 1건
  private static final int FLUSH_MS = Integer.parseInt(
      System.getenv().getOrDefault("WS_FLUSH_MS", "25")
  );
  private static final int MAX_DRAIN_PER_TICK = Integer.parseInt(
      System.getenv().getOrDefault("WS_MAX_DRAIN", "1") // ★ 1건씩만!
  );

  private static final long STALE_TICK_MS = Long.parseLong(
    System.getenv().getOrDefault("STALE_TICK_MS", "10000") // 10s
  );
  private static final long STALE_OB_MS = Long.parseLong(
      System.getenv().getOrDefault("STALE_OB_MS", "10000") // 10s
  );

  public WsServer(Vertx vertx, int port, int flushMsIgnored, RedisBus redis) {
    this.vertx = vertx; this.flushMs = FLUSH_MS; this.redis = redis;

    HttpServer http = vertx.createHttpServer();
    http.webSocketHandler(this::onWebSocket).listen(port);

    // 주기적으로 모두 큐에서 "한 건"씩만 빼서 전송
    vertx.setPeriodic(this.flushMs, tid -> flushAll());
  }

  private void onWebSocket(ServerWebSocket ws) {
    subs.put(ws, new ConcurrentHashMap<>());
    outBuf.put(ws, new ConcurrentLinkedQueue<>());

    ws.frameHandler(frame -> {
      if (!frame.isText()) return;
      var m = Jsons.parseMap(frame.textData());
      var op = (String)m.getOrDefault("op", "");

      @SuppressWarnings("unchecked")
      Map<String,Object> streams = (Map<String,Object>) m.get("streams");
      if (streams != null) {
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

          // 와일드카드는 스냅샷 생략
          if (!ALL.equals(symbol)) {
            sendSnapshots(ws, symbol, tfs, wantTicks, wantOb);
          }
        }
        case "unsubscribe" -> subs.get(ws).remove((String)m.get("symbol"));
        default -> {}
      }
    });

    ws.closeHandler(v -> { subs.remove(ws); outBuf.remove(ws); });
  }

  private void sendSnapshots(ServerWebSocket ws, String symbol, List<String> tfs, boolean ticks, boolean ob) {
    final long now = System.currentTimeMillis();

    // 1) 캔들: 각 TF 당 '최신 1건'만 보냄 (히스토리 전송 X)
    for (String tf : tfs) {
      var snap = redis.getCandle(tf, symbol); // Hash: 최신만
      if (snap != null && !snap.isEmpty()) {
        // (선택) 캔들도 너무 오래됐으면 스킵하고 싶다면 여기서 windowEnd/wm 기준으로 필터 가능
        enqueue(ws, Jsons.stringify(snap));
      }
    }

    // 2) 틱: 오래됐으면 스킵
    if (ticks) {
      var t = redis.getTick(symbol);
      if (t != null && !t.isEmpty()) {
        try {
          long ts = Long.parseLong(t.getOrDefault("ts", "0"));
          if (ts > 0 && (now - ts) <= STALE_TICK_MS) {
            enqueue(ws, Jsons.stringify(t));
          }
          // else: 너무 오래된 틱 스냅샷은 전송 안 함
        } catch (Exception ignore) { /* ts 파싱 실패 시 스킵 */ }
      }
    }

    // 3) 호가: 오래됐으면 스킵
    if (ob) {
      var obSnap = redis.hgetAll("ob:" + symbol);
      if (obSnap != null && !obSnap.isEmpty()) {
        try {
          long ts = Long.parseLong(obSnap.getOrDefault("ts", "0"));
          if (ts > 0 && (now - ts) <= STALE_OB_MS) {
            enqueue(ws, Jsons.stringify(obSnap));
          }
          // else: 오래된 호가 스냅샷 전송 안 함
        } catch (Exception ignore) { /* ts 파싱 실패 시 스킵 */ }
      }
    }
  }

  // 캔들: 심볼/TF 매칭 시 큐 적재
  public void enqueueToSubscribers(String symbol, String tf, String json) {
    for (var e : subs.entrySet()) {
      var map = e.getValue();
      Sub sSym = map.get(symbol);
      Sub sAll = map.get(ALL);
      boolean ok = (sSym != null && sSym.tfs().contains(tf)) || (sAll != null && sAll.tfs().contains(tf));
      if (ok) enqueue(e.getKey(), json);
    }
  }

  // 틱
  public void enqueueToTickSubscribers(String symbol, String json) {
    for (var e : subs.entrySet()) {
      var map = e.getValue();
      Sub sSym = map.get(symbol);
      Sub sAll = map.get(ALL);
      boolean ok = (sSym != null && sSym.wantTicks()) || (sAll != null && sAll.wantTicks());
      if (ok) enqueue(e.getKey(), json);
    }
  }

  // 호가
  public void enqueueToOrderBookSubscribers(String symbol, String json){
    subs.forEach((ws, map)->{
      Sub sSym = map.get(symbol);
      Sub sAll = map.get(ALL);
      if ((sSym != null && sSym.wantOb()) || (sAll != null && sAll.wantOb())) enqueue(ws, json);
    });
  }

  // ★ 즉시 write 금지: 무조건 큐에만 넣는다
  private void enqueue(ServerWebSocket ws, String json) {
    var q = outBuf.get(ws);
    if (q != null) q.offer(json);
  }

  // ★ 병합 없이 한 건씩만 드립
  private void flushAll() {
    outBuf.forEach((ws, q) -> {
      if (q.isEmpty()) return;
      int sent = 0;
      while (sent < MAX_DRAIN_PER_TICK && !ws.writeQueueFull()) {
        String s = q.poll();
        if (s == null) break;
        ws.writeTextMessage(s); // 1 이벤트 = 1 프레임
        sent++;
      }
    });
  }
}
