package com.example.candles;

import market.EnvelopeOuterClass.CandleUpdate;
import market.EnvelopeOuterClass.Trade;
import org.apache.flink.api.common.state.ValueState;
import org.apache.flink.api.common.state.ValueStateDescriptor;
import org.apache.flink.api.java.tuple.Tuple3;
import org.apache.flink.streaming.api.functions.KeyedProcessFunction;
import org.apache.flink.util.Collector;

import java.time.*;

public class MonthYearProcess extends KeyedProcessFunction<MonthYearProcess.Key, Tuple3<Trade, Long, String>, CandleUpdate> {
  public record Key(String symbol, long bucketStart, String tf) {}
  private final ZoneId zone; private final long latenessMs;
  private transient ValueState<OhlcAgg.Acc> state;

  public MonthYearProcess(ZoneId zone, long latenessMs) { this.zone = zone; this.latenessMs = latenessMs; }

  @Override public void open(org.apache.flink.api.common.functions.OpenContext ctx) throws Exception {
    state = getRuntimeContext().getState(new ValueStateDescriptor<>("ohlc", OhlcAgg.Acc.class));
  }

  @Override
  public void processElement(Tuple3<Trade, Long, String> value, Context ctx, Collector<CandleUpdate> out) throws Exception {
    Trade t = value.f0;

    OhlcAgg.Acc a = state.value();
    if (a == null) a = new OhlcAgg.Acc(); // 모든 필드 long, open/close는 -1L 센티넬

    a = new OhlcAgg().add(t, a);  // add는 long price/vol 기준

    state.update(a);

    // 첫 이벤트면 타이머 등록(버킷 종료 + 허용지연)
    if (a.vol == t.getVolume()) { // 이전 vol이 0이었다는 뜻
      long endExclusive = endOf(ctx.getCurrentKey().bucketStart(), ctx.getCurrentKey().tf());
      ctx.timerService().registerEventTimeTimer(endExclusive + latenessMs);
    }

    // 진행 중인 partial도 틱마다 내보내기(초저지연 UX)
    emit(out, ctx.getCurrentKey(), a, false);
  }

  @Override
  public void onTimer(long ts, OnTimerContext ctx, Collector<CandleUpdate> out) throws Exception {
    OhlcAgg.Acc a = state.value(); 
    if (a==null || a.open == -1L) return;
    emit(out, ctx.getCurrentKey(), a, true);
    state.clear();
  }

  private void emit(Collector<CandleUpdate> out, Key k, OhlcAgg.Acc a, boolean fin){
    long endExclusive = endOf(k.bucketStart(), k.tf());
    out.collect(CandleUpdate.newBuilder()
      .setSymbol(k.symbol()).setTimeframe(k.tf())
      .setWindowStart(k.bucketStart()).setWindowEnd(endExclusive)
      .setOpen(a.open).setHigh(a.high).setLow(a.low).setClose(a.close).setVolume(a.vol)
      .setIsFinal(fin).setWm(-1).build());
  }

  private long endOf(long bucketStart, String tf){
    ZonedDateTime z = Instant.ofEpochMilli(bucketStart).atZone(zone);
    return switch (tf) {
      case "1D" -> z.plusDays(1).toInstant().toEpochMilli();
      case "1M" -> z.plusMonths(1).toInstant().toEpochMilli();
      case "1Y" -> z.plusYears(1).toInstant().toEpochMilli();
      default   -> throw new IllegalArgumentException("Unsupported tf: " + tf);
    };
  }

  // 유틸: 버킷 시작 계산
  public static long dayStart(long ts, ZoneId z){
    ZonedDateTime d = Instant.ofEpochMilli(ts).atZone(z);
    return d.toLocalDate().atStartOfDay(z).toInstant().toEpochMilli();
  }
  public static long monthStart(long ts, ZoneId z){ 
    var d = Instant.ofEpochMilli(ts).atZone(z); 
    return d.withDayOfMonth(1).toLocalDate().atStartOfDay(z).toInstant().toEpochMilli(); 
  }
  public static long yearStart(long ts, ZoneId z){ 
    var d = Instant.ofEpochMilli(ts).atZone(z); 
    return LocalDate.of(d.getYear(),1,1).atStartOfDay(z).toInstant().toEpochMilli(); 
  }
}
