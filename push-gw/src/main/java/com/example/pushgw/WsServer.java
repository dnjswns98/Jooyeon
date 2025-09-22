package com.example.pushgw;

import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.ServerWebSocket;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class WsServer {
  record Sub(Set<String> tfs, boolean wantTicks, boolean wantOb) {}
  private static final String ALL = "*";

  private final Vertx vertx;
  private final int flushMs;
  private final RedisBus redis;
  private final ScheduledExecutorService cleanupExecutor;

  private final Map<ServerWebSocket, Map<String,Sub>> subs = new ConcurrentHashMap<>();
  private final Map<ServerWebSocket, ConcurrentLinkedQueue<String>> outBuf = new ConcurrentHashMap<>();
  private final Map<ServerWebSocket, ConcurrentLinkedQueue<byte[]>> outBin = new ConcurrentHashMap<>();
  private final Map<ServerWebSocket, Long> lastActivity = new ConcurrentHashMap<>();

  private static final int SNAP_DEPTH = parseEnvInt("SNAP_DEPTH", 300);

  // ★ 드립 속도 제어: 기본 25ms마다 1건
  private static final int FLUSH_MS = parseEnvInt("WS_FLUSH_MS", 25);
  private static final int MAX_DRAIN_PER_TICK = parseEnvInt("WS_MAX_DRAIN", 1); // ★ 1건씩만!

  private static final long STALE_TICK_MS = parseEnvLong("STALE_TICK_MS", 10000); // 10s
  private static final long STALE_OB_MS = parseEnvLong("STALE_OB_MS", 10000); // 10s
  private static final long CONNECTION_TIMEOUT_MS = parseEnvLong("CONNECTION_TIMEOUT_MS", 300000); // 5분

  // raw 채널 구독 관리
  private final Map<ServerWebSocket, Set<String>> rawChannels = new ConcurrentHashMap<>();

  public WsServer(Vertx vertx, int port, int flushMsIgnored, RedisBus redis) {
    this.vertx = vertx; 
    this.flushMs = FLUSH_MS; 
    this.redis = redis;
    this.cleanupExecutor = Executors.newScheduledThreadPool(1);

    HttpServer http = vertx.createHttpServer();
    http.webSocketHandler(this::onWebSocket).listen(port, result -> {
      if (result.succeeded()) {
        System.out.println("[WsServer] WebSocket server started on port " + port);
      } else {
        System.err.println("[WsServer] Failed to start WebSocket server: " + result.cause().getMessage());
      }
    });

    // 주기적으로 모두 큐에서 "한 건"씩만 빼서 전송
    vertx.setPeriodic(this.flushMs, tid -> flushAll());
    
    // 주기적으로 비활성 연결 정리 (1분마다)
    cleanupExecutor.scheduleAtFixedRate(this::cleanupInactiveConnections, 60, 60, TimeUnit.SECONDS);
  }

  // 환경변수 파싱 메서드들 (예외 처리 포함)
  private static int parseEnvInt(String key, int defaultValue) {
    try {
      String value = System.getenv().getOrDefault(key, String.valueOf(defaultValue));
      return Integer.parseInt(value);
    } catch (NumberFormatException e) {
      System.err.println("[WsServer] Invalid environment variable " + key + ", using default: " + defaultValue);
      return defaultValue;
    }
  }

  private static long parseEnvLong(String key, long defaultValue) {
    try {
      String value = System.getenv().getOrDefault(key, String.valueOf(defaultValue));
      return Long.parseLong(value);
    } catch (NumberFormatException e) {
      System.err.println("[WsServer] Invalid environment variable " + key + ", using default: " + defaultValue);
      return defaultValue;
    }
  }

  private void onWebSocket(ServerWebSocket ws) {
    subs.put(ws, new ConcurrentHashMap<>());
    outBuf.put(ws, new ConcurrentLinkedQueue<>());
    outBin.put(ws, new ConcurrentLinkedQueue<>());
    rawChannels.put(ws, Collections.newSetFromMap(new ConcurrentHashMap<>()));
    lastActivity.put(ws, System.currentTimeMillis());

    ws.frameHandler(frame -> {
      try {
        if (!frame.isText()) return;
        
        // 활동 시간 업데이트
        lastActivity.put(ws, System.currentTimeMillis());
        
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
          case "ping" -> {
            try {
              ws.writeTextMessage("{\"op\":\"pong\"}");
            } catch (Exception e) {
              System.err.println("[WsServer] Failed to send pong: " + e.getMessage());
              cleanupConnection(ws);
            }
          }
          case "subscribe" -> {
            String symbol = (String)m.get("symbol");
            if (symbol == null || symbol.trim().isEmpty()) {
              System.err.println("[WsServer] Invalid symbol in subscribe message");
              return;
            }
            
            @SuppressWarnings("unchecked")
            List<String> tfs = (List<String>) m.getOrDefault("timeframes", List.of("1s","1m"));
            boolean wantTicks = Boolean.parseBoolean(String.valueOf(m.getOrDefault("ticks", "false")));
            boolean wantOb    = Boolean.parseBoolean(String.valueOf(m.getOrDefault("orderbook","false")));
            System.out.println("[WsServer] Client " + ws.remoteAddress() + " subscribed to symbol=" + symbol + ", tfs=" + tfs + ", ticks=" + wantTicks + ", ob=" + wantOb);
            subs.get(ws).put(symbol, new Sub(new HashSet<>(tfs), wantTicks, wantOb));

            // 와일드카드는 스냅샷 생략
            if (!ALL.equals(symbol)) {
              sendSnapshots(ws, symbol, tfs, wantTicks, wantOb);
            }
          }
          case "unsubscribe" -> {
            String symbol = (String)m.get("symbol");
            if (symbol != null) {
              subs.get(ws).remove(symbol);
            }
          }
          case "subscribe_raw" -> { // { op: 'subscribe_raw', channels: ['candles','trades','quotes'] }
            @SuppressWarnings("unchecked")
            List<String> chs = (List<String>) m.getOrDefault("channels", List.of());
            rawChannels.get(ws).addAll(chs);
            System.out.println("[WsServer] Client " + ws.remoteAddress() + " subscribed RAW channels=" + chs);
          }
          case "unsubscribe_raw" -> {
            @SuppressWarnings("unchecked")
            List<String> chs = (List<String>) m.getOrDefault("channels", List.of());
            rawChannels.get(ws).removeAll(chs);
            System.out.println("[WsServer] Client " + ws.remoteAddress() + " unsubscribed RAW channels=" + chs);
          }
          default -> {
            System.err.println("[WsServer] Unknown operation: " + op);
          }
        }
      } catch (Exception e) {
        System.err.println("[WsServer] Error processing WebSocket frame: " + e.getMessage());
        e.printStackTrace();
        cleanupConnection(ws);
      }
    });

    ws.closeHandler(v -> cleanupConnection(ws));
    ws.exceptionHandler(e -> {
      System.err.println("[WsServer] WebSocket exception: " + e.getMessage());
      cleanupConnection(ws);
    });
  }

  private void sendSnapshots(ServerWebSocket ws, String symbol, List<String> tfs, boolean ticks, boolean ob) {
    final long now = System.currentTimeMillis();

    // 1) 캔들: 각 TF 당 '최신 1건'만 보냄 (히스토리 전송 X)
    for (String tf : tfs) {
      var snap = redis.getCandle(tf, symbol); // Hash: 최신만
      if (snap != null && !snap.isEmpty()) {
        // (선택) 캔들도 너무 오래됐으면 스킵하고 싶다면 여기서 windowEnd/wm 기준으로 필터 가능
        Map<String, Object> typedSnap = new HashMap<>();
        for (Map.Entry<String, String> entry : snap.entrySet()) {
            String k = entry.getKey();
            String v = entry.getValue();
            if (v == null) continue;
            switch (k) {
                case "open", "high", "low", "close", "volume", "windowStart", "windowEnd", "wm" -> {
                    try {
                        typedSnap.put(k, Long.parseLong(v));
                    } catch (NumberFormatException e) {
                        typedSnap.put(k, v);
                    }
                }
                case "isFinal" -> typedSnap.put(k, Boolean.parseBoolean(v));
                default -> typedSnap.put(k, v);
            }
        }
        enqueue(ws, Jsons.stringify(typedSnap));
      }
    }

    // 2) 틱: 오래됐으면 스킵
    if (ticks) {
      var t = redis.getTick(symbol);
      if (t != null && !t.isEmpty()) {
        try {
          long ts = Long.parseLong(t.getOrDefault("ts", "0"));
          if (ts > 0 && (now - ts) <= STALE_TICK_MS) {
            Map<String, Object> typedTick = new HashMap<>();
            for (Map.Entry<String, String> entry : t.entrySet()) {
                String k = entry.getKey();
                String v = entry.getValue();
                if (v == null) continue;
                switch (k) {
                    case "ts", "price", "volume", "change" -> {
                        try {
                            typedTick.put(k, Long.parseLong(v));
                        } catch (NumberFormatException e) {
                            typedTick.put(k, v);
                        }
                    }
                    default -> typedTick.put(k, v);
                }
            }
            enqueue(ws, Jsons.stringify(typedTick));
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
            Map<String, Object> typedOb = new HashMap<>();
            for (Map.Entry<String, String> entry : obSnap.entrySet()) {
                String k = entry.getKey();
                String v = entry.getValue();
                if (v == null) continue;
                switch (k) {
                    case "ts" -> {
                        try {
                            typedOb.put(k, Long.parseLong(v));
                        } catch (NumberFormatException e) {
                            typedOb.put(k, v);
                        }
                    }
                    case "isSnapshot" -> typedOb.put(k, Boolean.parseBoolean(v));
                    case "asks", "askSzs", "bids", "bidSzs" -> {
                        try {
                            List<Long> longList = new ArrayList<>();
                            if (v.length() > 2) { // Not "[]"
                                String[] items = v.substring(1, v.length() - 1).split(",");
                                for (String item : items) {
                                    longList.add(Long.parseLong(item.trim()));
                                }
                            }
                            typedOb.put(k, longList);
                        } catch (Exception e) {
                            typedOb.put(k, v); // Fallback to string
                        }
                    }
                    default -> typedOb.put(k, v);
                }
            }
            enqueue(ws, Jsons.stringify(typedOb));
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

  // RAW 채널용 바이너리 브로드캐스트
  public void enqueueBinaryToChannel(String channel, byte[] payload) {
    rawChannels.forEach((ws, set) -> {
      if (set.contains(channel)) enqueueBin(ws, payload);
    });
  }

  // ★ 즉시 write 금지: 무조건 큐에만 넣는다
  private void enqueue(ServerWebSocket ws, String json) {
    System.out.println("[WsServer] Enqueuing for " + ws.remoteAddress() + ": " + json);
    var q = outBuf.get(ws);
    if (q != null) {
      // 큐 크기 제한 (메모리 보호)
      if (q.size() > 1000) {
        System.err.println("[WsServer] Output buffer overflow for WebSocket, dropping message");
        q.clear(); // 큐가 너무 크면 비우기
      }
      q.offer(json);
    }
  }

  private void enqueueBin(ServerWebSocket ws, byte[] bin) {
    var q = outBin.get(ws);
    if (q != null) {
      if (q.size() > 1000) {
        System.err.println("[WsServer] Output BIN buffer overflow for WebSocket, dropping message");
        q.clear();
      }
      q.offer(bin);
    }
  }

  // ★ 병합 없이 한 건씩만 드립
  private void flushAll() {
    outBuf.forEach((ws, q) -> {
      if (q.isEmpty()) return;
      int sent = 0;
      while (sent < MAX_DRAIN_PER_TICK && !ws.writeQueueFull()) {
        String s = q.poll();
        if (s == null) break;
        try {
          ws.writeTextMessage(s); // 1 이벤트 = 1 프레임
          sent++;
        } catch (Exception e) {
          System.err.println("[WsServer] Failed to write message: " + e.getMessage());
          cleanupConnection(ws);
          break;
        }
      }
    });

    outBin.forEach((ws, q) -> {
      if (q.isEmpty()) return;
      int sent = 0;
      while (sent < MAX_DRAIN_PER_TICK && !ws.writeQueueFull()) {
        byte[] b = q.poll();
        if (b == null) break;
        try {
          ws.writeBinaryMessage(io.vertx.core.buffer.Buffer.buffer(b));
          sent++;
        } catch (Exception e) {
          System.err.println("[WsServer] Failed to write BIN message: " + e.getMessage());
          cleanupConnection(ws);
          break;
        }
      }
    });
  }

  // 연결 정리 메서드
  private void cleanupConnection(ServerWebSocket ws) {
    try {
      subs.remove(ws);
      outBuf.remove(ws);
      outBin.remove(ws);
      rawChannels.remove(ws);
      lastActivity.remove(ws);
      System.out.println("[WsServer] Cleaned up WebSocket connection");
    } catch (Exception e) {
      System.err.println("[WsServer] Error during connection cleanup: " + e.getMessage());
    }
  }

  // 비활성 연결 정리
  private void cleanupInactiveConnections() {
    long now = System.currentTimeMillis();
    List<ServerWebSocket> toRemove = new ArrayList<>();
    
    lastActivity.forEach((ws, lastTime) -> {
      if (now - lastTime > CONNECTION_TIMEOUT_MS) {
        toRemove.add(ws);
      }
    });
    
    for (ServerWebSocket ws : toRemove) {
      System.out.println("[WsServer] Removing inactive WebSocket connection");
      try {
        ws.close();
      } catch (Exception e) {
        System.err.println("[WsServer] Error closing inactive connection: " + e.getMessage());
      }
      cleanupConnection(ws);
    }
  }

  // 리소스 정리
  public void shutdown() {
    try {
      cleanupExecutor.shutdown();
      if (!cleanupExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
        cleanupExecutor.shutdownNow();
      }
      System.out.println("[WsServer] WebSocket server shutdown completed");
    } catch (InterruptedException e) {
      cleanupExecutor.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
