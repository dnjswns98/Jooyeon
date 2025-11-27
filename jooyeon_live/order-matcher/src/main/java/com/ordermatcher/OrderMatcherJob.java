package com.ordermatcher;

import com.ordermatcher.functions.OrderMatcher;
import com.ordermatcher.functions.*;
import com.ordermatcher.model.ExecutedOrder;
import com.ordermatcher.model.Trade;
import com.ordermatcher.sink.ExecutedOrderKafkaSink;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.api.common.serialization.DeserializationSchema;
import org.apache.flink.api.common.typeinfo.TypeInformation;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.connector.kafka.source.enumerator.initializer.OffsetsInitializer;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

public class OrderMatcherJob {
    private static final Logger LOG = LoggerFactory.getLogger(OrderMatcherJob.class);

    // 커스텀 ByteArrayDeserializer 구현
    public static class ByteArrayDeserializationSchema implements DeserializationSchema<byte[]> {
        @Override
        public byte[] deserialize(byte[] message) throws IOException {
            return message;
        }

        @Override
        public boolean isEndOfStream(byte[] nextElement) {
            return false;
        }

        @Override
        public TypeInformation<byte[]> getProducedType() {
            return TypeInformation.of(byte[].class);
        }
    }

    public static void main(String[] args) throws Exception {
        // 환경변수에서 설정 읽기
        String kafkaBootstrapServers = System.getenv().getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "kafka:9092");
        String tradeTopic = System.getenv().getOrDefault("KAFKA_TRADE_TOPIC", "ticks.trades.krw");
        String executeTopic = System.getenv().getOrDefault("KAFKA_EXECUTE_TOPIC", "order-executed");
        String kafkaGroupId = System.getenv().getOrDefault("KAFKA_GROUP_ID", "order-matcher-consumer");

        // Redis 설정
        String redisHost = System.getenv().getOrDefault("REDIS_HOST", "order_redis");
        String redisPortStr = System.getenv().getOrDefault("REDIS_PORT", "6379");
        int redisPort = Integer.parseInt(redisPortStr);
        String redisPassword = System.getenv("REDIS_PASSWORD");

        LOG.info("=== Starting Order Matcher Job ===");
        LOG.info("Kafka: {} -> {} -> {}", kafkaBootstrapServers, tradeTopic, executeTopic);
        LOG.info("Redis: {}:{} (password: {})", redisHost, redisPort, redisPassword != null ? "***" : "none");

        // Flink 실행 환경 설정
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1);

        // Kafka Source 생성 (커스텀 Deserializer 사용)
        KafkaSource<byte[]> tradeKafkaSource = KafkaSource.<byte[]>builder()
                .setBootstrapServers(kafkaBootstrapServers)
                .setTopics(tradeTopic)
                .setGroupId(kafkaGroupId)
                .setStartingOffsets(OffsetsInitializer.latest())
                .setValueOnlyDeserializer(new ByteArrayDeserializationSchema())
                .build();

        // Trade 데이터 스트림 생성
        DataStream<byte[]> tradeRawStream = env.fromSource(
                tradeKafkaSource,
                WatermarkStrategy.noWatermarks(),
                "Trade Source"
        );

        // Protobuf 바이트를 Trade 객체로 변환 및 필터링
        DataStream<Trade> tradeStream = tradeRawStream
                .map(new TradeParser())
                .name("Trade Parser")
                .filter(trade -> trade != null)
                .name("Filter Valid Trades");

        // 주문 매칭 처리
        DataStream<ExecutedOrder> executedOrderStream = tradeStream
                .process(new OrderMatcher(redisHost, redisPort, redisPassword))
                .name("Order Matcher");

        // 체결 결과를 Kafka로 전송
        DataStream<ExecutedOrder> kafkaStream = executedOrderStream
                .process(new ExecutedOrderKafkaSink(kafkaBootstrapServers, executeTopic))
                .name("Executed Order Kafka Sink");

        // 모니터링용 로그 출력
        kafkaStream
                .map(executedOrder -> {
                    String separator = "-".repeat(50);
                    return String.format(
                        "%s\n[ORDER EXECUTED]\nTradeId: %s | OfferId: %s\nPrice: %,d won | Quantity: %d\n%s", 
                        separator, executedOrder.tradeId, executedOrder.offerId, 
                        executedOrder.price, executedOrder.quantity, separator
                    );
                })
                .print();

        LOG.info("=== Job topology created ===");
        LOG.info("=== Waiting for Trade events... ===");

        // Job 실행
        env.execute("Order Matcher Job");
    }
}