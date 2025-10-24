package jooyeon.application.notify.sse;

import org.springframework.stereotype.Repository;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** 사용자별로 SseEmitter 목록을 관리 (여러 탭/기기 동시 구독 지원) */
@Repository
public class SseEmitterRepository {
    private final ConcurrentMap<Long, CopyOnWriteArrayList<SseEmitter>> byUser = new ConcurrentHashMap<>();

    public SseEmitter add(Long userId, SseEmitter emitter) {
        byUser.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(() -> remove(userId, emitter));
        emitter.onError(e -> remove(userId, emitter));
        return emitter;
    }

    public void remove(Long userId, SseEmitter emitter) {
        var list = byUser.get(userId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) byUser.remove(userId);
        }
    }

    public List<SseEmitter> emitters(Long userId) {
        return byUser.getOrDefault(userId, new CopyOnWriteArrayList<>());
    }
}
