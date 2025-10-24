package jooyeon.application.trading.dto.event;

import java.util.UUID;

/** Kafka 'order-executed' 메시지 DTO (부분체결도 이 메시지 1건) */
public record OrderExecutedMessage(
        UUID tradeId,    // 멱등키 = Trade PK
        UUID offerId,
        Integer quantity,
        Long price
) {}
