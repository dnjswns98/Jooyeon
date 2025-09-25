// Distributor.java
package com.example.pushgw;

import market.EnvelopeOuterClass.CandleUpdate;
import market.EnvelopeOuterClass.Envelope;
import market.EnvelopeOuterClass.OrderBookL5;
import market.EnvelopeOuterClass.Trade;
import java.util.*;

public class Distributor {
  private final WsServer ws;
  private final RedisBus redis;

  public Distributor(WsServer ws, RedisBus redis) { this.ws = ws; this.redis = redis; }

  // === RAW pass-through (no protobuf parsing) ===
  // channel: "candles" | "trades" | "quotes"
  public void forwardRaw(String channel, byte[] payload) {
    try {
      // 1) 가능한 경우 Protobuf Envelope로 디코드하여 기존 핸들러(onCandle/onOrderBook 등) 재사용
      Envelope env = Envelope.parseFrom(payload);

      // Candle → onCandle 통해 Redis(HSET/ZSET) 처리
      if (env.getPayloadCase() == Envelope.PayloadCase.CANDLE_UPDATE) {
        onCandle(env.getCandleUpdate());
      }

      // OrderBook(L5) → onOrderBook 통해 Redis(HSET) 처리
      if (env.getPayloadCase() == Envelope.PayloadCase.ORDER_BOOK_L5) {
        OrderBookL5 ob = env.getOrderBookL5();
        List<Long> asks = ob.getAsksList();
        List<Long> bids = ob.getBidsList();
        List<Long> askSzs = ob.getAskSzsList();
        List<Long> bidSzs = ob.getBidSzsList();
        onOrderBook(ob.getSymbol(), ob.getTs(), asks, askSzs, bids, bidSzs, ob.getIsSnapshot());
      }

      if (env.getPayloadCase() == Envelope.PayloadCase.TRADE) {
        Trade trade = env.getTrade();
        onTick(trade.getSymbol(), trade.getTs(), trade.getPrice(), trade.getVolume(), trade.getSide(), trade.getChange(), trade.getChangePercent(), trade.getAcmlVol(), trade.getAcmlTrPbmn(), trade.getCttr());
      }

      ws.enqueueBinaryToChannel(channel, payload);

      // Redis로 RAW 퍼블리시가 필요하면 RedisBus에 별도 publishRaw 추가하여 여기서 호출
      // 예) redis.publishRaw(channel, java.util.Map.of("channel", channel, "b64", java.util.Base64.getEncoder().encodeToString(payload)));

    } catch (Exception ignore) {
      // 2) 디코드 실패 시 기존 WS 브로드캐스트 유지
      try {
        ws.enqueueBinaryToChannel(channel, payload);
      } catch (Exception e) {
        System.err.println("[Distributor] forwardRaw failed: " + e.getMessage());
      }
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
  }

  public void onTick(String symbol, long ts, long price, long vol, String side, long change, String changePercent, long acmlVol, long acmlTrPbmn, String cttr) {
    // Redis
    redis.upsertTick(symbol, ts, price, vol, side, change, changePercent, acmlVol, acmlTrPbmn, cttr);
  }

  public void onQuote(String symbol, long ts, long bid, long ask, long bidSz, long askSz) {
    // Redis: 문자열 맵(HSET+PUB)로 유지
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
  }
}
