package com.example.candles;

import market.EnvelopeOuterClass.Envelope;
import market.EnvelopeOuterClass.EventType;
import market.EnvelopeOuterClass.Trade;
import market.EnvelopeOuterClass.CandleUpdate;

import org.apache.flink.api.common.serialization.Encoder;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.api.common.typeinfo.TypeInformation;
import org.apache.flink.api.common.typeinfo.Types;
import org.apache.flink.connector.file.sink.FileSink;
import org.apache.flink.streaming.api.functions.sink.filesystem.BucketAssigner;
import org.apache.flink.streaming.api.functions.sink.filesystem.BucketAssigner.Context;
import org.apache.flink.streaming.api.functions.sink.filesystem.rollingpolicies.DefaultRollingPolicy;
import org.apache.flink.connector.kafka.sink.KafkaRecordSerializationSchema;
import org.apache.flink.connector.kafka.sink.KafkaSink;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.core.fs.Path;
import org.apache.flink.core.io.SimpleVersionedSerializer;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.datastream.KeyedStream;
import org.apache.flink.streaming.api.datastream.SingleOutputStreamOperator;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.functions.sink.filesystem.bucketassigners.DateTimeBucketAssigner;
import org.apache.flink.streaming.api.windowing.assigners.TumblingEventTimeWindows;
import org.apache.flink.streaming.api.windowing.triggers.ContinuousEventTimeTrigger;

import org.apache.flink.api.common.serialization.SimpleStringEncoder;

import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.io.Serializable;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class CandleJob {
  public static void main(String[] args) throws Exception {
    String bootstrap = env("KAFKA_BOOTSTRAP", "kafka:9092");
    String ticksTopic = env("KAFKA_TOPIC_TRADES", "ticks.trades.krw");
    String candlesTopic = env("CANDLES_TOPIC", "candles.krw");
    String hdfsUri = env("HDFS_URI", "hdfs://hdfs-nn:9000");
    long latenessMs = Long.parseLong(env("ALLOWED_LATENESS_MS","2000"));
    long earlyMs = Long.parseLong(env("EARLY_FIRING_MS","100"));

    StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
    env.getConfig().setAutoWatermarkInterval(200);
    
    // === Kafka Source: 바이너리 Protobuf 직접 처리 ===
    KafkaSource<byte[]> source = KafkaSource.<byte[]>builder()
        .setBootstrapServers(bootstrap)
        .setTopics(ticksTopic)
        .setGroupId("flink-candle")
        .setValueOnlyDeserializer(new org.apache.flink.api.common.serialization.DeserializationSchema<byte[]>() {
            @Override
            public byte[] deserialize(byte[] message) throws java.io.IOException {
                return message;
            }
            @Override
            public boolean isEndOfStream(byte[] next) { return false; }
            @Override
            public org.apache.flink.api.common.typeinfo.TypeInformation<byte[]> getProducedType() {
                return org.apache.flink.api.common.typeinfo.TypeInformation.of(byte[].class);
            }
        })
        .build();

    DataStream<byte[]> rawBytes = env.fromSource(source, WatermarkStrategy.noWatermarks(), "kafka-source");
    
    // 바이너리를 Envelope로 변환
    DataStream<Envelope> raw = rawBytes.map(bytes -> {
        try {
            return Envelope.parseFrom(bytes);
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse bytes to Envelope", e);
        }
    }).name("bytes-to-envelope");

    // === A) HDFS 보관(JSON 라인 저장 — 운영은 Parquet/Iceberg 권장) ===
    // DataStream<String> ledger = raw.map(CandleJob::toJsonLine);

    // FileSink<String> hdfsSink = FileSink
    //     .forRowFormat(new Path(hdfsUri + "/lake/ticks.krw"), new SimpleStringEncoder<String>("UTF-8"))
    //     .withRollingPolicy(
    //         DefaultRollingPolicy.builder()
    //             .withRolloverInterval(Duration.ofMinutes(15))
    //             .withInactivityInterval(Duration.ofMinutes(5))
    //             .withMaxPartSize(1024L * 1024L * 128L) // 128MB
    //             .build()
    //     )
    //     .withBucketAssigner(new DateTimeBucketAssigner<>("yyyy/MM/dd/HH", Util.KST))
    //     .build();

    // ledger.sinkTo(hdfsSink); // A-branch

    // === B) 실시간 캔들 ===
    // TRADE만 추출 → 이벤트타임/WM
    WatermarkStrategy<Trade> wm = WatermarkStrategy
        .<Trade>forBoundedOutOfOrderness(Duration.ofSeconds(2))
        .withTimestampAssigner((trade, ts) -> trade.getTs());

    KeyedStream<Trade, String> trades = raw
        .filter(e -> e.getType() == EventType.TRADE)
        .map(Envelope::getTrade)
        .returns(market.EnvelopeOuterClass.Trade.class)
        .assignTimestampsAndWatermarks(wm)
        .keyBy(Trade::getSymbol);

    // 1s / 1m: Tumbling + Early Firing + 허용지연
    SingleOutputStreamOperator<CandleUpdate> sec = trades
        .window(TumblingEventTimeWindows.of(Duration.ofSeconds(1)))
        .trigger(ContinuousEventTimeTrigger.of(Duration.ofMillis(earlyMs)))
        .allowedLateness(Duration.ofMillis(latenessMs))
        .aggregate(new OhlcAgg(), new AttachWindow("1s"))
        .returns(TypeInformation.of(CandleUpdate.class));

    SingleOutputStreamOperator<CandleUpdate> min = trades
        .window(TumblingEventTimeWindows.of(Duration.ofMinutes(1)))
        .trigger(ContinuousEventTimeTrigger.of(Duration.ofMillis(earlyMs)))
        .allowedLateness(Duration.ofMillis(latenessMs))
        .aggregate(new OhlcAgg(), new AttachWindow("1m"))
        .returns(TypeInformation.of(CandleUpdate.class));;

    // 1M / 1Y: 캘린더 버킷 + 타이머 (partial 틱마다, final 타이머)
    ZoneId zone = Util.KST;

    DataStream<CandleUpdate> day = trades
        .map(t -> new org.apache.flink.api.java.tuple.Tuple3<>(
            t, MonthYearProcess.dayStart(t.getTs(), zone), "D"))
        .returns(Types.TUPLE(
            Types.GENERIC(Trade.class), Types.LONG, Types.STRING))
        .keyBy(t3 -> new MonthYearProcess.Key(
            t3.f0.getSymbol(), (long) t3.f1, (String) t3.f2))
        .process(new MonthYearProcess(zone, latenessMs))
        .returns(TypeInformation.of(CandleUpdate.class));

    DataStream<CandleUpdate> mon = trades
        .map(t -> new org.apache.flink.api.java.tuple.Tuple3<>(
            t, MonthYearProcess.monthStart(t.getTs(), zone), "M"))
        .returns(                                         // ★ 추가
            Types.TUPLE(Types.GENERIC(Trade.class), Types.LONG, Types.STRING))
        .keyBy(t3 -> new MonthYearProcess.Key(t3.f0.getSymbol(), (long) t3.f1, (String) t3.f2))
        .process(new MonthYearProcess(zone, latenessMs))
        .returns(TypeInformation.of(CandleUpdate.class));;

    DataStream<CandleUpdate> yr = trades
        .map(t -> new org.apache.flink.api.java.tuple.Tuple3<>(
            t, MonthYearProcess.yearStart(t.getTs(), zone), "Y"))
        .returns(                                         // ★ 추가
            Types.TUPLE(Types.GENERIC(Trade.class), Types.LONG, Types.STRING))
        .keyBy(t3 -> new MonthYearProcess.Key(t3.f0.getSymbol(), (long) t3.f1, (String) t3.f2))
        .process(new MonthYearProcess(zone, latenessMs))
        .returns(TypeInformation.of(CandleUpdate.class));;

    DataStream<CandleUpdate> allCandles = sec.union(min).union(day).union(mon).union(yr);

    Encoder<CandleUpdate> candleJsonEncoder = (c, out) -> {
        out.write(candleToJsonLine(c).getBytes(StandardCharsets.UTF_8));
        out.write('\n');
    };

    FileSink<CandleUpdate> candlesHdfsSink = FileSink
        .forRowFormat(new Path(hdfsUri + "/lake/candles.krw/charts"), candleJsonEncoder)
        .withRollingPolicy(
            DefaultRollingPolicy.builder()
                .withRolloverInterval(Duration.ofMinutes(15))
                .withInactivityInterval(Duration.ofMinutes(5))
                .withMaxPartSize(128L * 1024L * 1024L)
                .build()
        )
        // @chart/와 동일한 구조: /charts/{chartType}/{symbol}/{yyyy}/{MM}/{dd}/{HH}/
        .withBucketAssigner(new CandleBucketAssigner(Util.KST))
        .withBucketCheckInterval(60_000L)
        .build();

    // CandleUpdate 스트림을 바로 싱크에 연결
    allCandles.sinkTo(candlesHdfsSink);

    // === Kafka Sink: candles.krw (Protobuf) ===
    KafkaSink<CandleUpdate> candleSink = KafkaSink.<CandleUpdate>builder()
        .setBootstrapServers(bootstrap)
        .setRecordSerializer(
            KafkaRecordSerializationSchema.<CandleUpdate>builder()
                .setTopic(candlesTopic)
                .setValueSerializationSchema(new CandleSerde())
                .setKeySerializationSchema(c -> c.getSymbol().getBytes(StandardCharsets.UTF_8))
                .build()
        )
        .build();

    allCandles.sinkTo(candleSink);

    env.execute("Candles (A: HDFS ledger, B: 1s/1m/1M/1Y)");
  }

  static String env(String k, String d) {
    String v = System.getenv(k);
    return v == null ? d : v;
  }

  static String toJsonLine(Envelope e) {
    // 운영에선 Parquet/Iceberg 권장. 여기선 간단 JSON 라인으로.
    return "{\"type\":\"" + e.getType() + "\",\"symbol\":\"" +
        (e.getType() == EventType.TRADE ? e.getTrade().getSymbol() : "") +
        "\",\"ts\":" + (e.getType() == EventType.TRADE ? e.getTrade().getTs() : 0) + "}";
  }

  static String candleToJsonLine(CandleUpdate c) {
  // windowStart/End는 ms epoch 유지. 필요시 ISO8601로 바꿔도 됨.
  return new StringBuilder(256)
      .append("{\"symbol\":\"").append(c.getSymbol()).append('"')
      .append(",\"timeframe\":\"").append(c.getTimeframe()).append('"')
      .append(",\"windowStart\":").append(c.getWindowStart())
      .append(",\"windowEnd\":").append(c.getWindowEnd())
      .append(",\"open\":").append(c.getOpen())
      .append(",\"high\":").append(c.getHigh())
      .append(",\"low\":").append(c.getLow())
      .append(",\"close\":").append(c.getClose())
      .append(",\"volume\":").append(c.getVolume())
      .append(",\"isFinal\":").append(c.getIsFinal())
      .append(",\"wm\":").append(c.getWm())
      .append('}')
      .toString();
  }

  static class CandleBucketAssigner implements BucketAssigner<CandleUpdate, String>, Serializable {
     private static final long serialVersionUID = 1L;

    private final ZoneId zone;
    private transient DateTimeFormatter fmt;

    CandleBucketAssigner(ZoneId zone) { this.zone = zone; }

    @Override
    public String getBucketId(CandleUpdate c, Context context) {
        if (fmt == null) { // 재생성 (task 측에서 초기화)
            fmt = DateTimeFormatter.ofPattern("yyyy/MM/dd/HH");
        }
        String tsPath = fmt.format(Instant.ofEpochMilli(c.getWindowStart()).atZone(this.zone));
        // @chart/와 동일한 구조: /charts/{chartType}/{symbol}/{yyyy}/{MM}/{dd}/{HH}/
        return c.getTimeframe() + "/" + c.getSymbol() + "/" + tsPath;
    }

    @Override
    public SimpleVersionedSerializer<String> getSerializer() {
        return STRING_SV_SERIALIZER;
    }
  }

  private static final SimpleVersionedSerializer<String> STRING_SV_SERIALIZER =
    new SimpleVersionedSerializer<String>() {
      @Override public int getVersion() { return 1; }

      @Override public byte[] serialize(String s) throws IOException {
        return s.getBytes(StandardCharsets.UTF_8);
      }

      @Override public String deserialize(int version, byte[] serialized) throws IOException {
        // 단일 버전만 사용
        return new String(serialized, StandardCharsets.UTF_8);
      }
  };
}
