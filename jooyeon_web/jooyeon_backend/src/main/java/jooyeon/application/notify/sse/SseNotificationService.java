package jooyeon.application.notify.sse;

import jooyeon.application.notify.dto.OfferFillNotification;
import jooyeon.application.trading.entity.Offer.OfferStatus;
import jooyeon.application.trading.entity.Offer.OfferType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** 스트림 열기 + 특정 유저에게 이벤트 전송 */
@Service
@RequiredArgsConstructor
public class SseNotificationService {

    private final SseEmitterRepository repository;

    @Value("${notify.sse.timeout-ms:3600000}")
    private long timeoutMs;

    /** userId로 스트림 오픈 + 초기 INIT 이벤트 송신 */
    public SseEmitter openStream(Long userId) {
        var emitter = new SseEmitter(timeoutMs);
        repository.add(userId, emitter);
        try {
            emitter.send(SseEmitter.event().name("INIT").data("ok"));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }

    /** 주문 상태 알림 (이벤트명은 자유 — 예: ORDER_STATUS) */
    public void sendOfferStatus(Long userId, UUID offerId, OfferType type, String name, Integer quantity, String eventName, OfferStatus status) {
        var payload = new OfferFillNotification(offerId, type, name, quantity ,status);
        sendToUser(userId, eventName, payload);
    }

    /** 공통 전송 */
    public void sendToUser(Long userId, String eventName, Object payload) {
        List<SseEmitter> targets = repository.emitters(userId);
        for (SseEmitter emitter : targets) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(payload));
            } catch (IOException ex) {
                emitter.complete();
                repository.remove(userId, emitter);
            }
        }
    }
}
