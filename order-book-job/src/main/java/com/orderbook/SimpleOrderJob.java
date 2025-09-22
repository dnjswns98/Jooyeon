package com.orderbook;

import com.orderbook.functions.OrderParser;
import com.orderbook.Order;
import com.orderbook.sink.RedisSink;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.api.common.serialization.SimpleStringSchema;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.connector.kafka.source.enumerator.initializer.OffsetsInitializer;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SimpleOrderJob {
    private static final Logger LOG = LoggerFactory.getLogger(SimpleOrderJob.class);

    public static void main(String[] args) throws Exception {
        // 환경변수에서 Kafka 설정 읽기
        String kafkaBootstrapServers = System.getenv().getOrDefault("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092");
        String kafkaTopic = System.getenv().getOrDefault("KAFKA_TOPIC", "new-orders");
        String kafkaGroupId = System.getenv().getOrDefault("KAFKA_GROUP_ID", "order-book-consumer");

        // 환경변수에서 Redis 설정 읽기 (Docker Compose 환경변수명과 일치)
        String redisHost = System.getenv().getOrDefault("REDIS_HOST", "localhost");
        String redisPortStr = System.getenv().getOrDefault("REDIS_PORT", "6379");
        int redisPort = Integer.parseInt(redisPortStr);
        String redisPassword = System.getenv("REDIS_PASSWORD");

        LOG.info("=== Starting Order Book Job ===");
        LOG.info("Kafka: {}:{} ({})", kafkaBootstrapServers, kafkaTopic, kafkaGroupId);
        LOG.info("Redis: {}:{} (password: {})", redisHost, redisPort, redisPassword != null ? "***" : "none");

        // Flink 실행 환경 설정
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1); // 순서 보장을 위해 병렬성 1로 설정

        // Kafka Source 생성
        KafkaSource<String> kafkaSource = KafkaSource.<String>builder()
                .setBootstrapServers(kafkaBootstrapServers)
                .setTopics(kafkaTopic)
                .setGroupId(kafkaGroupId)
                .setStartingOffsets(OffsetsInitializer.latest())
                .setValueOnlyDeserializer(new SimpleStringSchema())
                .build();

        // 데이터 스트림 생성
        DataStream<String> kafkaStream = env.fromSource(
                kafkaSource,
                WatermarkStrategy.noWatermarks(),
                "CDC Source"
        );

        // CDC 메시지를 Order 객체로 변환 및 필터링
        DataStream<Order> orderStream = kafkaStream
                .map(new OrderParser())
                .name("Order Parser")
                .filter(order -> order != null)
                .name("Filter Valid Orders");

        // Redis에 저장
        orderStream
                .addSink(new RedisSink(redisHost, redisPort, redisPassword))
                .name("Redis Sink");

        // 모니터링용 로그 출력
        orderStream
                .map(order -> {
                    String action = "OPEN".equals(order.status) ? "SAVED" : "CANCELLED";
                    String separator = "-".repeat(50);
                    return String.format(
                        "%s\n[ORDER %s]\nUser: %s | Stock: %s | Type: %s | Status: %s\nPrice: %,d won | Quantity: %d\nOffer ID: %s\n%s", 
                        separator, action, order.userId, order.stockCode, order.type, 
                        order.status, order.price, order.quantity, order.offerId, separator
                    );
                })
                .print();

        LOG.info("=== Job topology created ===");
        LOG.info("=== Waiting for CDC events... ===");

        // Job 실행
        env.execute("Order Book Job");
    }
}