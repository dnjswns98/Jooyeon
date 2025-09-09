package com.example.candles;

import market.EnvelopeOuterClass.CandleUpdate;
import market.EnvelopeOuterClass.Trade;
import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

public class AttachWindow extends ProcessWindowFunction<OhlcAgg.Acc, CandleUpdate, String, TimeWindow> {
  private final String timeframe;
  public AttachWindow(String timeframe){ this.timeframe = timeframe; }

  @Override
  public void process(String symbol, Context ctx, Iterable<OhlcAgg.Acc> accs, Collector<CandleUpdate> out) {
    OhlcAgg.Acc a = accs.iterator().next();
    if (Double.isNaN(a.open) || Double.isNaN(a.close)) return;
    boolean isFinal = ctx.currentWatermark() >= ctx.window().getEnd(); // WM가 창 끝을 지났으면 확정
    out.collect(CandleUpdate.newBuilder()
        .setSymbol(symbol).setTimeframe(timeframe)
        .setWindowStart(ctx.window().getStart()).setWindowEnd(ctx.window().getEnd())
        .setOpen(a.open).setHigh(a.high).setLow(a.low).setClose(a.close).setVolume(a.vol)
        .setIsFinal(isFinal).setWm(ctx.currentWatermark()).build());
  }
}
