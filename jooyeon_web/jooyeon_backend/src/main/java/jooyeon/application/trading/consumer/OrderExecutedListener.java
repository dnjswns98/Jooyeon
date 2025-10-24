package jooyeon.application.trading.consumer;

import jooyeon.application.trading.dto.event.OrderExecutedMessage;
import jooyeon.application.trading.service.SettlementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

/** order-executed 수신 → 정산 서비스 호출 → 성공 시 수동 커밋 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExecutedListener {

    private final SettlementService settlementService;

//    @RetryableTopic(
//            attempts = "3",
//            backoff = @Backoff(delay = 800, multiplier = 2.0),
//            autoCreateTopics = "true",
//            dltTopicSuffix = ".DLT"
//    )
    @KafkaListener(
            topics = "#{'${trading.kafka.topic.order-executed}'}",
            containerFactory = "orderExecutedKafkaListenerContainerFactory"
    )
    public void onMessage(
            @Payload OrderExecutedMessage msg,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            Acknowledgment ack
    ) {
        log.info("[Kafka][OrderExecutedListener] 수신: tradeId={}, offerId={}, quantity={}, price={}, key={}",
                msg.tradeId(), msg.offerId(), msg.quantity(), msg.price(), key);
        try {
            settlementService.applyExecution(msg);
            ack.acknowledge();
            log.info("[Kafka][OrderExecutedListener] 처리 성공: tradeId={}", msg.tradeId());
        } catch (Exception e) {
            log.error("order-executed 처리 실패: tradeId={}, offerId={}, reason={}",
                    msg.tradeId(), msg.offerId(), e.getMessage(), e);
            throw e;
        }
    }
}
