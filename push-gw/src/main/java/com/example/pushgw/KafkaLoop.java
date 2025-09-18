package com.example.pushgw;

import market.EnvelopeOuterClass.CandleUpdate;
import market.EnvelopeOuterClass.Envelope;
import market.EnvelopeOuterClass.EventType;
import market.EnvelopeOuterClass.Trade;
import market.EnvelopeOuterClass.QuoteL1;
import market.EnvelopeOuterClass.OrderBookL5;
// 필요하면 AUCTION/HALT도 추가
// import market.EnvelopeOuterClass.Auction;
// import market.EnvelopeOuterClass.Halt;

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
    p.put(ConsumerConfig.GROUP_ID_CONFIG, "push-gw");
    p.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
    p.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
        org.apache.kafka.common.serialization.ByteArrayDeserializer.class.getName());
    p.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");
    p.put(ConsumerConfig.FETCH_MIN_BYTES_CONFIG, 1);
    p.put(ConsumerConfig.FETCH_MAX_WAIT_MS_CONFIG, 50);   // 기본 500 → 50ms
    p.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 200); 

    try (KafkaConsumer<String, byte[]> c = new KafkaConsumer<>(p)) {
      List<String> topics = new ArrayList<>();
      topics.add(candlesTopic);
      topics.add(tradesTopic);
      topics.add(quotesTopic);
      c.subscribe(topics);

      while (true) {
        ConsumerRecords<String, byte[]> polled = c.poll(Duration.ofMillis(50));
        for (ConsumerRecord<String, byte[]> r : polled) {
          try {
            String topic = r.topic();
            if (topic.equals(candlesTopic)) {
              CandleUpdate cu = CandleUpdate.parseFrom(r.value());
              dist.onCandle(cu);
              continue;
            }

            // trades/quotes는 Envelope로 통일
            Envelope env = Envelope.parseFrom(r.value());
            EventType t = env.getType();

            if (topic.equals(tradesTopic)) {
              if (t == EventType.TRADE && env.hasTrade()) {
                Trade tr = env.getTrade();
                dist.onTick(tr.getSymbol(), tr.getTs(), tr.getPrice(), tr.getVolume(), tr.getSide(), tr.getChange(), tr.getChangePercent());
              }
              // (optional) 만약 프로듀서가 trades 토픽에 다른 타입도 보낸다면 안전하게 무시
              continue;
            }

            if (topic.equals(quotesTopic)) {
              switch (t) {
                case QUOTE -> {
                  if (env.hasQuote()) {
                    QuoteL1 q = env.getQuote();
                    // L1을 orderbook 메시지로 변환(클라 호환)
                    dist.onOrderBook(
                      q.getSymbol(), q.getTs(),
                      List.of(q.getAsk()), List.of(q.getAskSz()),
                      List.of(q.getBid()), List.of(q.getBidSz()),
                      true // 스냅샷 취급
                    );
                  }
                }
                case ORDERBOOK -> {
                  if (env.hasOrderBookL5()) {
                    OrderBookL5 ob = env.getOrderBookL5();
                    dist.onOrderBook(
                      ob.getSymbol(), ob.getTs(),
                      ob.getAsksList(), ob.getAskSzsList(),
                      ob.getBidsList(), ob.getBidSzsList(),
                      ob.getIsSnapshot()
                    );
                  }
                }
                default -> { /* ignore */ }
              }
              continue;
            }

          } catch (Exception perRecord) {
            perRecord.printStackTrace();
          }
        }
      }
    } catch (Exception e) {
      e.printStackTrace();
    }
  }
}
