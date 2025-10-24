package com.example.candles;

import market.EnvelopeOuterClass.Trade;
import org.apache.flink.api.common.functions.AggregateFunction;

public class OhlcAgg implements AggregateFunction<Trade, OhlcAgg.Acc, OhlcAgg.Acc> {
  static class Acc {
    long openTs = Long.MAX_VALUE, closeTs = Long.MIN_VALUE;
    long open = Long.MIN_VALUE, high = Long.MIN_VALUE, low = Long.MAX_VALUE, close = Long.MIN_VALUE, vol = 0L;
  }
  @Override public Acc createAccumulator() { return new Acc(); }
  @Override public Acc add(Trade t, Acc a) {
    if (t.getTs() < a.openTs) { a.openTs = t.getTs(); a.open = t.getPrice(); }
    if (t.getTs() >= a.closeTs) { a.closeTs = t.getTs(); a.close = t.getPrice(); }
    a.high = Math.max(a.high, t.getPrice());
    a.low  = Math.min(a.low,  t.getPrice());
    a.vol += t.getVolume();
    return a;
  }
  @Override public Acc getResult(Acc a) { return a; }
  @Override public Acc merge(Acc x, Acc y) {
    Acc a = new Acc();
    if (x.openTs <= y.openTs) { a.openTs=x.openTs; a.open=x.open; } else { a.openTs=y.openTs; a.open=y.open; }
    if (x.closeTs >= y.closeTs){ a.closeTs=x.closeTs; a.close=x.close; } else { a.closeTs=y.closeTs; a.close=y.close; }
    a.high = Math.max(x.high, y.high); a.low = Math.min(x.low, y.low); a.vol = x.vol + y.vol;
    return a;
  }
}
