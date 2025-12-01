package com.example.candles;

import market.EnvelopeOuterClass.Candle;
import market.EnvelopeOuterClass.Trade;
import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

public class AttachWindow extends ProcessWindowFunction<OhlcAgg.Acc, Candle, String, TimeWindow> {
  private final String timeframe;
  public AttachWindow(String timeframe){ this.timeframe = timeframe; }

  @Override
  public void process(String symbol, Context ctx, Iterable<OhlcAgg.Acc> accs, Collector<Candle> out) {
    OhlcAgg.Acc a = accs.iterator().next();
    // long 타입은 NaN이 될 수 없으므로 초기값(Long.MIN_VALUE) 체크
    if (a.open == Long.MIN_VALUE || a.close == Long.MIN_VALUE || a.vol == 0L) return;
    
    // 윈도우 종료 시점에 process가 호출되므로 항상 최종 캔들로 간주
    // Flink의 윈도우 함수는 윈도우가 종료될 때만 process를 호출하므로 항상 isFinal=true
    long windowEnd = ctx.window().getEnd();
    long currentWatermark = ctx.currentWatermark();
    
    // 윈도우 종료 시점에 호출되므로 항상 최종 캔들 생성
    out.collect(Candle.newBuilder()
        .setSymbol(symbol).setTimeframe(timeframe)
        .setWindowStart(ctx.window().getStart()).setWindowEnd(windowEnd)
        .setOpen(a.open).setHigh(a.high).setLow(a.low).setClose(a.close).setVolume(a.vol)
        .setIsFinal(true).setWm(currentWatermark).build());
  }
}
