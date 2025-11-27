package jooyeon.application.kis.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class KisTokenService {

    private static final String NS = "KIS:TOKEN:";
    private static final long REFRESH_MARGIN_MS = Duration.ofMinutes(10).toMillis();

    private final StringRedisTemplate redis;
    private final RestTemplate rt;
    private final KisApiProperties props;

    /** record 대신 일반 클래스로 변경 (getter 제공) */
    public static class Token {
        private final String accessToken;
        private final String tokenType;
        private final long expiresAtEpochMs;

        public Token(String accessToken, String tokenType, long expiresAtEpochMs) {
            this.accessToken = accessToken;
            this.tokenType = tokenType;
            this.expiresAtEpochMs = expiresAtEpochMs;
        }

        public String getAccessToken() {
            return accessToken;
        }

        public String getTokenType() {
            return tokenType;
        }

        public long getExpiresAtEpochMs() {
            return expiresAtEpochMs;
        }
    }

    public Token getValidTokenFromFirstCredential() {
        var cred = props.credentials().get(0);
        return getValidToken(cred.key(), cred.secret());
    }

    public Token getValidToken(String appKey, String appSecret) {
        String rkey = NS + appKey;
        var map = redis.<String, String>opsForHash().entries(rkey);
        long now = System.currentTimeMillis();

        if (map != null && !map.isEmpty()) {
            var access = map.get("access_token");
            var type = map.get("token_type");
            var expStr = map.get("expires_at_epoch_ms");
            long exp = expStr != null ? Long.parseLong(expStr) : 0L;

            if (access != null && type != null && exp > 0 && exp - now > REFRESH_MARGIN_MS) {
                return new Token(access, type, exp);
            }
        }
        return issueAndStore(appKey, appSecret);
    }

    private Token issueAndStore(String appKey, String appSecret) {
        String url = props.baseUrl() + "/oauth2/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        // application/x-www-form-urlencoded 바디
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("appkey", appKey);
        form.add("appsecret", appSecret);

        HttpEntity<MultiValueMap<String, String>> req = new HttpEntity<>(form, headers);

        ResponseEntity<Map<String, Object>> res = rt.exchange(
                url, HttpMethod.POST, req, new ParameterizedTypeReference<>() {
                });
        Map<String, Object> json = res.getBody();
        if (json == null) {
            throw new IllegalStateException("Empty token response");
        }

        String access = Objects.toString(json.get("access_token"), null);
        String type = Objects.toString(json.get("token_type"), "Bearer");
        String kstExp = Objects.toString(json.get("access_token_token_expired"), null);
        long expEpoch = parseKstToEpochMs(kstExp);

        if (access == null || expEpoch == 0L) {
            throw new IllegalStateException("Invalid token response: " + json);
        }

        String rkey = NS + appKey;
        redis.opsForHash().putAll(rkey, Map.of(
                "access_token", access,
                "token_type", type,
                "expires_at_epoch_ms", String.valueOf(expEpoch)));
        return new Token(access, type, expEpoch);
    }

    private long parseKstToEpochMs(String kst) {
        if (kst == null || kst.isBlank())
            return 0L;
        var fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        var zdt = LocalDateTime.parse(kst, fmt).atZone(ZoneId.of("Asia/Seoul"));
        return zdt.toInstant().toEpochMilli();
    }
}