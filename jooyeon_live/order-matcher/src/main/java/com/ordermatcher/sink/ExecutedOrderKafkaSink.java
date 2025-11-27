package com.ordermatcher.sink;

import com.ordermatcher.model.ExecutedOrder;
import org.apache.flink.streaming.api.functions.ProcessFunction;
import org.apache.flink.util.Collector;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Properties;

public class ExecutedOrderKafkaSink extends ProcessFunction<ExecutedOrder, ExecutedOrder> {
    private static final Logger LOG = LoggerFactory.getLogger(ExecutedOrderKafkaSink.class);
    
    private final String bootstrapServers;
    private final String topic;
    private transient KafkaProducer<String, String> producer;
    
    public ExecutedOrderKafkaSink(String bootstrapServers, String topic) {
        this.bootstrapServers = bootstrapServers;
        this.topic = topic;
    }
    
    @Override
    public void open(org.apache.flink.api.common.functions.OpenContext openContext) throws Exception {
        super.open(openContext);
        initProducer();
    }
    
    @Override
    public void processElement(ExecutedOrder value, ProcessFunction<ExecutedOrder, ExecutedOrder>.Context context, Collector<ExecutedOrder> collector) throws Exception {
        try {
            String json = value.toJson();
            String key = value.tradeId.toString(); // tradeId를 Key로 변경
            
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, json);
            producer.send(record);
            
            LOG.info("Sent to Kafka: TradeId={}, OfferId={}, Price={}, Quantity={}", 
                    value.tradeId, value.offerId, value.price, value.quantity);
                    
            // 다음 operator로 전달
            collector.collect(value);
        } catch (Exception e) {
            LOG.error("Failed to send to Kafka: {}", value, e);
            throw e;
        }
    }
    
    private void initProducer() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.ACKS_CONFIG, "1");
        props.put(ProducerConfig.RETRIES_CONFIG, 3);
        
        producer = new KafkaProducer<>(props);
        LOG.info("Kafka producer initialized for topic: {}", topic);
    }
    
    @Override
    public void close() throws Exception {
        if (producer != null) {
            producer.close();
        }
        super.close();
    }
}