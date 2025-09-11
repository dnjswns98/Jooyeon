package jooyeon.common.external.fastapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jooyeon.application.game.dto.fastapi.DayBarDto;
import jooyeon.application.game.dto.fastapi.FastApiPredictDto;
import jooyeon.application.game.dto.fastapi.FastApiStartDto;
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
    private final String predictPath;
    private final ObjectMapper objectMapper;

    @Autowired
    public FastApiClient(
            @Qualifier("fastApiRestClient") RestClient rest,
            @Value("${simulation.fastapi.start-path}") String startPath,
            @Value("${simulation.fastapi.predict-path}") String predictPath,
            ObjectMapper objectMapper
    ) {
        this.rest = rest;
        this.startPath = startPath;
        this.predictPath = predictPath;
        this.objectMapper = objectMapper;
    }

    public Map<String, List<DayBarDto>> start(FastApiStartDto body) {
        return postJson(startPath, body);
    }

    public Map<String, List<DayBarDto>> predict(FastApiPredictDto body) {
        return postJson(predictPath, body);
    }

    /** 요청은 news+stock, 응답은 최상위 { code: [DayBar...] } 형태 */
    public Map<String, List<DayBarDto>> postJson(String path, Object body) {
        final String raw;
        try {
            raw = rest.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value(); // getRawStatusCode() deprecated
            System.out.println("=== FastAPI ERROR (HTTP) ===");
            System.out.println("status=" + status + " " + e.getStatusText());
            System.out.println("body=" + e.getResponseBodyAsString());
            throw new IllegalStateException("FastAPI 호출 실패: HTTP " + status + " - " + e.getStatusText(), e);
        } catch (ResourceAccessException e) {
            System.out.println("=== FastAPI ERROR (IO) ===");
            System.out.println("message=" + e.getMessage());
            throw new IllegalStateException("FastAPI 통신 오류", e);
        } catch (RestClientException e) {
            System.out.println("=== FastAPI ERROR (REST) ===");
            System.out.println("message=" + e.getMessage());
            throw new IllegalStateException("FastAPI 호출 오류", e);
        }

        try {
            return objectMapper.readValue(raw, new TypeReference<>() {});
        } catch (Exception e) {
            System.out.println("=== FastAPI PARSE ERROR ===");
            System.out.println("raw=" + raw);
            throw new IllegalStateException("FastAPI 응답 파싱 실패", e);
        }
    }
}
