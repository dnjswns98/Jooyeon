package jooyeon.common.external.fastapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jooyeon.application.game.dto.start.DayBarDto;
import jooyeon.application.game.dto.start.FastApiStartDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

import java.util.List;
import java.util.Map;

@Component
public class FastApiClient {

    private final RestClient rest;
    private final String startPath;
    private final ObjectMapper objectMapper;

    @Autowired
    public FastApiClient(
            @Qualifier("fastApiRestClient") RestClient rest,
            @Value("${simulation.fastapi.start-path}") String startPath,
            ObjectMapper objectMapper
    ) {
        this.rest = rest;
        this.startPath = startPath;
        this.objectMapper = objectMapper;
    }

    /** 요청은 news+stock, 응답은 최상위 { code: [DayBar...] } 형태 */
    public Map<String, List<DayBarDto>> start(FastApiStartDto body) {
        if (body == null) {
            throw new IllegalArgumentException("FastAPI request body must not be null");
        }

        String raw;
        try {
            raw = rest.post()
                    .uri(startPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

        } catch (RestClientResponseException e) { // 4xx/5xx
            System.out.println("=== FastAPI ERROR (HTTP) ===");
            System.out.println("status=" + e.getRawStatusCode() + " " + e.getStatusText());
            System.out.println("body=" + e.getResponseBodyAsString());
            throw new IllegalStateException(
                    "FastAPI 호출 실패: HTTP " + e.getRawStatusCode() + " - " + e.getStatusText(), e);

        } catch (ResourceAccessException e) { // 연결/타임아웃 등 I/O
            System.out.println("=== FastAPI ERROR (IO) ===");
            System.out.println("message=" + e.getMessage());
            Throwable root = e.getRootCause() != null ? e.getRootCause() : e;
            System.out.println("rootCause=" + root.getClass().getSimpleName() + ": " + root.getMessage());
            throw new IllegalStateException("FastAPI 통신 오류(연결/타임아웃)", e);

        } catch (RestClientException e) { // 기타 RestClient 예외
            System.out.println("=== FastAPI ERROR (REST) ===");
            System.out.println("message=" + e.getMessage());
            throw new IllegalStateException("FastAPI 호출 중 알 수 없는 오류", e);
        }

        // 역직렬화
        try {
            return objectMapper.readValue(
                    raw,
                    new TypeReference<Map<String, List<DayBarDto>>>() {}
            );
        } catch (Exception e) {
            System.out.println("=== FastAPI PARSE ERROR ===");
            System.out.println("raw=" + raw);
            System.out.println("message=" + e.getMessage());
            throw new IllegalStateException("FastAPI 응답 파싱 실패", e);
        }
    }
}
