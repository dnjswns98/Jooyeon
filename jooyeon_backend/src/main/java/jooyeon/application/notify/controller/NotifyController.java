package jooyeon.application.notify.controller;

import io.swagger.v3.oas.annotations.Operation;
import jooyeon.application.notify.dto.TestRequestDto;
import jooyeon.application.notify.sse.SseNotificationService;
import jooyeon.common.jwt.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

/**
 * GET /api/v1/notify/stream?token=eyJ...
 * - SecurityConfig에서 이 경로는 permitAll (다른 API는 기존 인증 유지)
 * - 여기서 직접 JWT를 검증하고 userId 추출
 */
@RestController
@RequestMapping("/api/v1/notify")
@RequiredArgsConstructor
public class NotifyController {

    private final SseNotificationService sse;
    private final JwtProvider jwtProvider;

    @Operation(summary = "SSE 알림 스트림 구독", description = "클라이언트가 서버로부터 실시간 알림을 받기 위해 구독하는 API")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam(name = "token", required = false) String token) {
        if (!StringUtils.hasText(token) || !jwtProvider.validateToken(token)) {
            throw new IllegalArgumentException("잘못되었거나 없는 토큰입니다.");
        }
        Long userId = jwtProvider.getUserIdFromToken(token);
        if (userId == null) {
            throw new IllegalArgumentException("사용자 ID를 확인할 수 없습니다.");
        }
        return sse.openStream(userId);
    }

    @Operation(summary = "테스트용 알림 보내기")
    @PostMapping("/test")
    public void send(TestRequestDto dto) {
        sse.sendOfferStatus(
                dto.userId(),
                dto.offerId(),
                dto.type(),
                dto.name(),
                dto.quantity(),
                "ORDER_STATUS",
                dto.status());
    }
}
