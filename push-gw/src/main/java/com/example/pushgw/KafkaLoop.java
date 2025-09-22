package com.example.pushgw;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class KafkaLoop implements Runnable {
  private final String bootstrap;
  private final String candlesTopic; // ex) candles.krw
  private final String tradesTopic;  // ex) ticks.trades.krw
  private final String quotesTopic;  // ex) ticks.quotes.krw
  private final Distributor dist;

  public KafkaLoop(String bootstrap, String candlesTopic, String tradesTopic, String quotesTopic, Distributor dist) {
    this.bootstrap = bootstrap;
    this.candlesTopic = candlesTopic;
    this.tradesTopic = tradesTopic;
    this.quotesTopic = quotesTopic;
    this.dist = dist;
  }

  @Override
  public void run() {
    Properties p = new Properties();
    p.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap);
    String groupId = System.getenv().getOrDefault("KAFKA_GROUP_ID", "push-gw");
    p.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
    p.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
    p.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
        org.apache.kafka.common.serialization.ByteArrayDeserializer.class.getName());
    p.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    p.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "true");
    p.put(ConsumerConfig.AUTO_COMMIT_INTERVAL_MS_CONFIG, "1000");
    p.put(ConsumerConfig.FETCH_MIN_BYTES_CONFIG, 1);
    p.put(ConsumerConfig.FETCH_MAX_WAIT_MS_CONFIG, 50);
    p.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 200);
    p.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, "30000");
    p.put(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, "10000");
    p.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, "300000");
    p.put(ConsumerConfig.RETRY_BACKOFF_MS_CONFIG, "1000");
    p.put(ConsumerConfig.RECONNECT_BACKOFF_MS_CONFIG, "1000");
    p.put(ConsumerConfig.RECONNECT_BACKOFF_MAX_MS_CONFIG, "10000"); 

    try (KafkaConsumer<String, byte[]> c = new KafkaConsumer<>(p)) {
      List<String> topics = new ArrayList<>();
      topics.add(candlesTopic);
      topics.add(tradesTopic);
      topics.add(quotesTopic);
      c.subscribe(topics);
      System.out.println("[KafkaLoop] Started consuming from topics: " + topics);

      while (true) {
        try {
          ConsumerRecords<String, byte[]> polled = c.poll(Duration.ofMillis(50));
          for (ConsumerRecord<String, byte[]> r : polled) {
            try {
              String topic = r.topic();
              byte[] payload = r.value();
              if (payload == null) continue;

              if (topic.equals(candlesTopic)) {
                dist.forwardRaw("candles", payload);
                continue;
              }
              if (topic.equals(tradesTopic)) {
                dist.forwardRaw("trades", payload);
                continue;
              }
              if (topic.equals(quotesTopic)) {
                dist.forwardRaw("quotes", payload);
                continue;
              }
            } catch (Exception perRecord) {
              System.err.println("[KafkaLoop] Error processing record from topic " + r.topic() +
                               " partition " + r.partition() + " offset " + r.offset() + ": " + perRecord.getMessage());
              perRecord.printStackTrace();
            }
          }
        } catch (Exception pollException) {
          System.err.println("[KafkaLoop] Error during poll: " + pollException.getMessage());
          pollException.printStackTrace();
          try { Thread.sleep(1000); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
        }
      }
    } catch (Exception e) {
      System.err.println("[KafkaLoop] Fatal error in Kafka consumer: " + e.getMessage());
      e.printStackTrace();
    }
  }
}
