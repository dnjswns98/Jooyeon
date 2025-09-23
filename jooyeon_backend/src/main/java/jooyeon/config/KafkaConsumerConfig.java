package jooyeon.config;

import jooyeon.application.trading.dto.event.OrderExecutedMessage;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class KafkaConsumerConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Value("${spring.kafka.consumer.group-id}")
    private String groupId;

    @Value("${spring.kafka.consumer.enable-auto-commit}")
    private boolean enableAutoCommit;

    @Value("${spring.kafka.consumer.auto-offset-reset}")
    private String autoOffsetReset;

    @Bean
    public ConsumerFactory<String, OrderExecutedMessage> consumerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false); // 수동 커밋 확정
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, autoOffsetReset);

        // JSON 역직렬화기 인스턴스를 명시적으로 구성 (헤더 타입정보 미사용)
        JsonDeserializer<OrderExecutedMessage> valueDeserializer =
                new JsonDeserializer<>(OrderExecutedMessage.class, false);
        valueDeserializer.addTrustedPackages("jooyeon.*");

        return new DefaultKafkaConsumerFactory<>(
                props,
                new StringDeserializer(),
                valueDeserializer
        );
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, OrderExecutedMessage>
    orderExecutedKafkaListenerContainerFactory(
            ConsumerFactory<String, OrderExecutedMessage> consumerFactory
    ) {
        var factory = new ConcurrentKafkaListenerContainerFactory<String, OrderExecutedMessage>();
        factory.setConsumerFactory(consumerFactory);

        // 비즈니스 성공 시 즉시 커밋
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);

        // 토픽 파티션 수와 맞추기 (예: 파티션 3개면 3)
        factory.setConcurrency(3);

        return factory;
    }
}
