// Distributor.java
package com.example.pushgw;

import market.EnvelopeOuterClass.CandleUpdate;
import java.util.*;
import java.util.Base64;

public class Distributor {
  private final WsServer ws;
  private final RedisBus redis;

  public Distributor(WsServer ws, RedisBus redis) { this.ws = ws; this.redis = redis; }

  // === RAW pass-through (no protobuf parsing) ===
  // channel: "candles" | "trades" | "quotes"
  public void forwardRaw(String channel, byte[] payload) {
    try {
      // WS: binary frame로 그대로 브로드캐스트 (심볼 구독 없이 채널 단위)
      ws.enqueueBinaryToChannel(channel, payload);

      // Redis: 그대로 base64로 pub (필요시 비활성화 가능)
      Map<String, String> m = new HashMap<>();
      m.put("channel", channel);
      m.put("b64", Base64.getEncoder().encodeToString(payload));
      // 선택: 키 없이 pub만. 기존 Redis 구조에 영향 최소화
      // 주석 해제 시 구현 필요: redis.publishRaw(channel, m)
    } catch (Exception e) {
      System.err.println("[Distributor] forwardRaw failed: " + e.getMessage());
    }
  }

  public void onCandle(CandleUpdate c) {
    // --- Redis: 문자열 맵 유지 ---
    Map<String,String> fields = new HashMap<>();
    fields.put("type","candle");
    fields.put("tf", c.getTimeframe());
    fields.put("symbol", c.getSymbol());
    fields.put("open",   String.valueOf(c.getOpen()));
    fields.put("high",   String.valueOf(c.getHigh()));
    fields.put("low",    String.valueOf(c.getLow()));
    fields.put("close",  String.valueOf(c.getClose()));
    fields.put("volume", String.valueOf(c.getVolume()));
    fields.put("windowStart", String.valueOf(c.getWindowStart()));
    fields.put("windowEnd",   String.valueOf(c.getWindowEnd()));
    fields.put("isFinal",     String.valueOf(c.getIsFinal()));
    fields.put("wm",          String.valueOf(c.getWm()));
    redis.upsertCandle(c.getTimeframe(), c.getSymbol(), fields);
    redis.appendCandleHist(c.getTimeframe(), c.getSymbol(), fields);

    // --- WS: 진짜 타입으로 보내기 ---
    Map<String,Object> evt = new HashMap<>();
    evt.put("type","candle");
    evt.put("tf", c.getTimeframe());
    evt.put("symbol", c.getSymbol());
    evt.put("open",   c.getOpen());
    evt.put("high",   c.getHigh());
    evt.put("low",    c.getLow());
    evt.put("close",  c.getClose());
    evt.put("volume", c.getVolume());
    evt.put("windowStart", c.getWindowStart());
    evt.put("wm", c.getWm());
    evt.put("windowEnd", c.getWindowEnd());
    evt.put("isFinal", c.getIsFinal());
    ws.enqueueToSubscribers(c.getSymbol(), c.getTimeframe(), Jsons.stringify(evt));
  }

  public void onTick(String symbol, long ts, long price, long vol, String side, long change, String changePercent) {
    // Redis
    redis.upsertTick(symbol, ts, price, vol, side, change, changePercent);

    // WS
    Map<String,Object> m = new HashMap<>();
    m.put("type","tick");
    m.put("symbol", symbol);
    m.put("ts", ts);
    m.put("price", price);
    m.put("volume", vol);
    m.put("side", side);
    // 퍼센트는 문자열 유지 (예: "+2.81")
    m.put("changePercent", changePercent);
    m.put("change", change);
    ws.enqueueToTickSubscribers(symbol, Jsons.stringify(m));
  }

  public void onQuote(String symbol, long ts, long bid, long ask, long bidSz, long askSz) {
    // 1) WS: 진짜 타입으로
    Map<String,Object> m = new HashMap<>();
    m.put("type","orderbook");
    m.put("symbol", symbol);
    m.put("ts", ts);
    m.put("asks", List.of(ask));
    m.put("askSzs", List.of(askSz));
    m.put("bids", List.of(bid));
    m.put("bidSzs", List.of(bidSz));
    m.put("isSnapshot", true);
    ws.enqueueToOrderBookSubscribers(symbol, Jsons.stringify(m));

    // 2) Redis: 문자열 맵(HSET+PUB)로도 유지
    Map<String,String> r = new HashMap<>();
    r.put("type", "orderbook");
    r.put("symbol", symbol);
    r.put("ts", String.valueOf(ts));
    r.put("asks", "[" + ask + "]");
    r.put("askSzs", "[" + askSz + "]");
    r.put("bids", "[" + bid + "]");
    r.put("bidSzs", "[" + bidSz + "]");
    r.put("isSnapshot", "true");
    redis.upsertOrderBook(symbol, r);
  }

  public void onOrderBook(String symbol, long ts, List<Long> asks, List<Long> aSzs,
                          List<Long> bids, List<Long> bSzs, boolean isSnapshot) {
    // Redis(HSET) 용 기존 Map<String,String>은 필요 시 유지하되,
    // WS로는 실제 배열/불린 타입으로 보내기
    Map<String,Object> m = new HashMap<>();
    m.put("type","orderbook");
    m.put("symbol", symbol);
    m.put("ts", ts);
    m.put("asks",  asks);
    m.put("askSzs", aSzs);
    m.put("bids",  bids);
    m.put("bidSzs", bSzs);
    m.put("isSnapshot", isSnapshot);

    // Redis는 기존대로
    Map<String,String> r = new HashMap<>();
    r.put("type","orderbook");
    r.put("symbol", symbol);
    r.put("ts", String.valueOf(ts));
    r.put("asks",  asks.toString());
    r.put("askSzs", aSzs.toString());
    r.put("bids",  bids.toString());
    r.put("bidSzs", bSzs.toString());
    r.put("isSnapshot", String.valueOf(isSnapshot));
    redis.upsertOrderBook(symbol, r);

    ws.enqueueToOrderBookSubscribers(symbol, Jsons.stringify(m));
  }
}
