package com.example.pushgw;

import market.EnvelopeOuterClass.CandleUpdate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Distributor {
  private final WsServer ws;
  private final RedisBus redis;

  private final java.util.concurrent.atomic.AtomicLong cntC = new java.util.concurrent.atomic.AtomicLong();
  private final java.util.concurrent.atomic.AtomicLong cntT = new java.util.concurrent.atomic.AtomicLong();
  private final java.util.concurrent.atomic.AtomicLong cntO = new java.util.concurrent.atomic.AtomicLong();

  public Distributor(WsServer ws, RedisBus redis) { this.ws = ws; this.redis = redis; }

  public void onCandle(CandleUpdate c) {
    if ((cntC.incrementAndGet() % 500) == 0) {
      System.out.println("[push-gw] candles sent: " + cntC.get());
    }
    // Redis Hash 업서트
    Map<String,String> fields = new HashMap<>();
    fields.put("type", "candle");
    fields.put("tf", c.getTimeframe());
    fields.put("symbol", c.getSymbol());
    fields.put("open", String.valueOf(c.getOpen()));
    fields.put("high", String.valueOf(c.getHigh()));
    fields.put("low",  String.valueOf(c.getLow()));
    fields.put("close",String.valueOf(c.getClose()));
    fields.put("volume",String.valueOf(c.getVolume()));
    fields.put("windowStart", String.valueOf(c.getWindowStart()));
    fields.put("windowEnd",   String.valueOf(c.getWindowEnd()));
    fields.put("isFinal",     String.valueOf(c.getIsFinal()));
    fields.put("wm",          String.valueOf(c.getWm()));

    // ✅ 최신 1개 해시 + pub (기존)
    redis.upsertCandle(c.getTimeframe(), c.getSymbol(), fields);

    // ✅ 히스토리 버퍼에 누적 (부분 캔들 포함)
    redis.appendCandleHist(c.getTimeframe(), c.getSymbol(), fields);

    // ✅ WS 브로드캐스트(기존대로)
    ws.enqueueToSubscribers(c.getSymbol(), c.getTimeframe(), Jsons.toJson(fields));
  }

  public void onTick(String symbol, long ts, long price, long vol, String side, long change, String changePercent) {
    if ((cntT.incrementAndGet() % 500) == 0) {
      System.out.println("[push-gw] ticks sent: " + cntT.get());
    }
    redis.upsertTick(symbol, ts, price, vol, side, change, changePercent);
    Map<String, String> m = new HashMap<>();
    m.put("type", "tick");
    m.put("symbol", symbol);
    m.put("ts", String.valueOf(ts));
    m.put("price", String.valueOf(price));
    m.put("volume", String.valueOf(vol));
    m.put("side", side);
    m.put("changePercent", changePercent);
    m.put("change", String.valueOf(change));
    ws.enqueueToTickSubscribers(symbol, Jsons.toJson(m));
  }

  public void onQuote(String symbol, long ts, long bid, long ask, long bidSz, long askSz) {
    if ((cntO.incrementAndGet() % 500) == 0) {
      System.out.println("[push-gw] orderbooks sent: " + cntO.get());
    }
    Map<String,String> m = new HashMap<>();
    m.put("type", "orderbook");     // ✅ 'quote' -> 'orderbook'로 통일
    m.put("symbol", symbol);
    m.put("ts", String.valueOf(ts));
    m.put("asks", "[" + ask + "]");     // L1을 L5 형식과 맞추기 위해 배열 형태 문자열
    m.put("askSzs", "[" + askSz + "]");
    m.put("bids", "[" + bid + "]");
    m.put("bidSzs", "[" + bidSz + "]");
    m.put("isSnapshot", "true");

    redis.upsertOrderBook(symbol, m);
    ws.enqueueToOrderBookSubscribers(symbol, Jsons.toJson(m)); // ✅ orderbook 구독자에게
  }

  public void onOrderBook(String symbol, long ts, List<Long> asks, List<Long> aSzs,
                        List<Long> bids, List<Long> bSzs, boolean isSnapshot) {
    Map<String,String> m = new HashMap<>();
    m.put("type","orderbook"); m.put("symbol",symbol); m.put("ts", String.valueOf(ts));
    // JSON 배열 문자열로 직렬화 (작고 단순)
    m.put("asks", asks.toString());   // "[..., ...]"
    m.put("askSzs", aSzs.toString());
    m.put("bids", bids.toString());
    m.put("bidSzs", bSzs.toString());
    m.put("isSnapshot", String.valueOf(isSnapshot));

    redis.upsertOrderBook(symbol, m);           // HSET & PUBLISH
    ws.enqueueToOrderBookSubscribers(symbol, Jsons.toJson(m)); // WS 브로드캐스트(코얼레싱)
  }

  public void onQuote(String symbol, long ts, long bid, long ask) {
    // 크기 정보 없는 호출을 크기 0으로 위임
    onQuote(symbol, ts, bid, ask, 0L, 0L);
  }
}
