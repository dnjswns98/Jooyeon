package com.example.pushgw;

import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.core.http.ServerWebSocket;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public class WsServer {
  record Sub(Set<String> tfs, boolean wantTicks, boolean wantOb) {}

  private static final String ALL = "*";

  private static final int DEFAULT_SNAP_DEPTH =
      Integer.parseInt(System.getenv().getOrDefault("SNAP_DEPTH", "300"));

  // 배치 한계 (프레임이 너무 커지지 않도록)
  private static final int MAX_BATCH_MESSAGES =
      Integer.parseInt(System.getenv().getOrDefault("MAX_BATCH_MESSAGES", "500")); // 메시지 개수
  private static final int MAX_BATCH_BYTES =
      Integer.parseInt(System.getenv().getOrDefault("MAX_BATCH_BYTES", "524288")); // 512KB
  private static final int MAX_ENQUEUED_PER_CLIENT =
    Integer.parseInt(System.getenv().getOrDefault("MAX_ENQUEUED_PER_CLIENT", "5000"));

  private final Vertx vertx;
  private final int flushMs;           // 0 이면 즉시 전송 모드
  private final RedisBus redis;

  // 구독/버퍼
  private final Map<ServerWebSocket, Map<String, Sub>> subs = new ConcurrentHashMap<>();
  private final Map<ServerWebSocket, ConcurrentLinkedQueue<String>> outBuf = new ConcurrentHashMap<>();

  public WsServer(Vertx vertx, int port, int flushMs, RedisBus redis) {
    this.vertx = vertx; this.flushMs = flushMs; this.redis = redis;

    HttpServerOptions opts = new HttpServerOptions()
        .setTcpNoDelay(true)                 // 작은 프레임 지연 방지
        .setCompressionSupported(false);     // (선택) 소량 프레임은 압축 이득 < 지연
    HttpServer http = vertx.createHttpServer(opts);

    http.webSocketHandler(this::onWebSocket).listen(port);

    if (flushMs > 0) {
      vertx.setPeriodic(flushMs, tid -> flushAll());
    }
  }

  private void onWebSocket(ServerWebSocket ws) {
    subs.put(ws, new ConcurrentHashMap<>());
    outBuf.put(ws, new ConcurrentLinkedQueue<>());

    ws.frameHandler(frame -> {
      if (!frame.isText()) return;
      var msg = frame.textData();
      var m = Jsons.parseMap(msg);
      var op = String.valueOf(m.getOrDefault("op", ""));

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

          // 와일드카드 구독은 스냅샷 생략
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

  private void sendSnapshots(ServerWebSocket ws, String symbol, List<String> tfs, boolean ticks, boolean ob) {
    // 라이브 우선: 스냅샷은 작은 청크로 백그라운드 push
    for (String tf : tfs) {
      var hist = redis.lastCandlesAsc(tf, symbol, DEFAULT_SNAP_DEPTH);
      sendSnapshotChunks(ws, hist, 100); // 100개씩
      var snap = redis.getCandle(tf, symbol);
      if (snap != null && !snap.isEmpty()) send(ws, Jsons.toJson(snap)); // 최신 1개
    }
    if (ticks) {
      var t = redis.getTick(symbol);
      if (t != null && !t.isEmpty()) send(ws, Jsons.toJson(t));
    }
    if (ob) {
      var obSnap = redis.hgetAll("ob:" + symbol);
      if (obSnap != null && !obSnap.isEmpty()) send(ws, Jsons.toJson(obSnap));
    }
  }

  // 이벤트 루프를 독점하지 않게 양보하면서 전송
  private void sendSnapshotChunks(ServerWebSocket ws, List<String> items, int chunkSize) {
    if (items == null || items.isEmpty()) return;
    final int n = items.size();
    final int[] idx = {0};
    Runnable step = new Runnable() {
      @Override public void run() {
        int end = Math.min(idx[0] + chunkSize, n);
        // 스냅샷도 너무 큰 한방 프레임을 피하려고 writeArray 사용
        writeArray(ws, items.subList(idx[0], end));
        idx[0] = end;
        if (idx[0] < n) {
          // 다음 턴에 양보 후 계속
          vertx.runOnContext(v -> this.run());
        }
      }
    };
    vertx.runOnContext(v -> step.run());
  }

  // === 브로드캐스트 ===
  public void enqueueToSubscribers(String symbol, String tf, String json) {
    subs.forEach((ws, map) -> {
      var sSym = map.get(symbol);
      var sAll = map.get(ALL);
      boolean ok = (sSym != null && sSym.tfs().contains(tf))
                || (sAll != null && (sAll.tfs().isEmpty() || sAll.tfs().contains(tf)));
      if (ok) send(ws, json);
    });
  }

  public void enqueueToTickSubscribers(String symbol, String json) {
    subs.forEach((ws, map) -> {
      var sSym = map.get(symbol);
      var sAll = map.get(ALL);
      boolean ok = (sSym != null && sSym.wantTicks())
                || (sAll != null && sAll.wantTicks());
      if (ok) send(ws, json);
    });
  }

  public void enqueueToOrderBookSubscribers(String symbol, String json) {
    subs.forEach((ws, map) -> {
      var sSym = map.get(symbol);
      var sAll = map.get(ALL);
      boolean ok = (sSym != null && sSym.wantOb())
                || (sAll != null && sAll.wantOb());
      if (ok) send(ws, json);
    });
  }

  // === 전송 경로 (즉시/배치 공용) ===
  private void send(ServerWebSocket ws, String json) {
    if (flushMs <= 0) {
      writeWs(ws, json);
    } else {
      var q = outBuf.get(ws);
      if (q != null) {
        if (q.size() > MAX_ENQUEUED_PER_CLIENT) {
          // 느린 클라 보호: 가장 오래된 것 일부 드롭 (스냅샷/중간 틱 희생, 최신 유지)
          for (int i = 0; i < 100; i++) q.poll();
        }
        q.offer(json);
      }
    }
  }

  private void flushAll() {
    outBuf.forEach((ws, q) -> {
      if (q == null || q.isEmpty()) return;

      // 제한을 두고 여러 프레임으로 나눠 보냄
      int sent = 0;
      int bytes = 0;
      List<String> chunk = new ArrayList<>(Math.min(q.size(), MAX_BATCH_MESSAGES));

      String s;
      while ((s = q.poll()) != null) {
        int size = s.length(); // 근사치
        if (!chunk.isEmpty() && (sent + 1 > MAX_BATCH_MESSAGES || bytes + size > MAX_BATCH_BYTES)) {
          writeArray(ws, chunk);
          chunk.clear();
          sent = 0; bytes = 0;
        }
        chunk.add(s);
        sent++; bytes += size;
      }
      if (!chunk.isEmpty()) writeArray(ws, chunk);
    });
  }

  private void chunkedSend(ServerWebSocket ws, List<String> items) {
    if (items == null || items.isEmpty()) return;
    int sent = 0, bytes = 0;
    List<String> chunk = new ArrayList<>(Math.min(items.size(), MAX_BATCH_MESSAGES));
    for (String s : items) {
      int size = s.length();
      if (!chunk.isEmpty() && (sent + 1 > MAX_BATCH_MESSAGES || bytes + size > MAX_BATCH_BYTES)) {
        writeArray(ws, chunk);
        chunk.clear();
        sent = 0; bytes = 0;
      }
      chunk.add(s);
      sent++; bytes += size;
    }
    if (!chunk.isEmpty()) writeArray(ws, chunk);
  }

  private void writeArray(ServerWebSocket ws, List<String> chunk) {
    // ["...","..."] 형태로 직접 조립 (StringBuilder로 가벼움)
    StringBuilder sb = new StringBuilder(2 + chunk.stream().mapToInt(String::length).sum() + chunk.size());
    sb.append('[');
    for (int i = 0; i < chunk.size(); i++) {
      if (i > 0) sb.append(',');
      sb.append(chunk.get(i));
    }
    sb.append(']');
    writeWs(ws, sb.toString());
  }

  private void writeWs(ServerWebSocket ws, String text) {
    if (ws.writeQueueFull()) {
      // 백프레셔: 큐가 비워질 때까지 대기 후 재시도
      ws.drainHandler(v -> {
        ws.drainHandler(null);
        ws.writeTextMessage(text);
      });
    } else {
      ws.writeTextMessage(text);
    }
  }
}
