package com.jooyeon.ingester;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

public class DbAuth {
  public static final class RateLimitedException extends RuntimeException {
    public final long retryAfterMillis;
    public RateLimitedException(String msg, long retryAfterMillis) {
        super(msg); this.retryAfterMillis = retryAfterMillis;
    }
  }

  private static final ObjectMapper M = new ObjectMapper();
  private static final ConcurrentHashMap<String, State> STATES = new ConcurrentHashMap<>();

  private static final class State {
    volatile AccessToken token;
    final AtomicLong nextAllowedAt = new AtomicLong(0);
  }

  public static final class AccessToken {
    public final String token;     // Bearer
    public final long   expireIn;  // 초 (문서: expire_in)
    public final long   issuedAtMs;
    public AccessToken(String token, long expireIn, long issuedAtMs) {
      this.token = token; this.expireIn = expireIn; this.issuedAtMs = issuedAtMs;
    }
    public long expiresEpochMs() { return issuedAtMs + expireIn * 1000L; }
    @Override public String toString() { return "AccessToken{token=****, expireIn=" + expireIn + "s}"; }
  }

  public static AccessToken getOrIssueToken(String baseUrl, String appKey, String appSecret) {
    String key = appKey + "|" + appSecret;
    State st = STATES.computeIfAbsent(key, k -> new State());

    long now = System.currentTimeMillis();
    // 1) 캐시 토큰 유효하면 반환(만료 10분 전까지)
    if (st.token != null && now < st.token.expiresEpochMs() - 10 * 60_000L) {
        return st.token;
    }

    // 2) 쿨다운이면 레이트리밋 예외로 알림
    long na = st.nextAllowedAt.get();
    if (now < na) {
        throw new RateLimitedException("cooling down until " + na, na - now);
    }

    synchronized (st) {
        // 더블 체크
        now = System.currentTimeMillis();
        if (st.token != null && now < st.token.expiresEpochMs() - 10 * 60_000L) return st.token;
        if (now < st.nextAllowedAt.get()) {
        throw new RateLimitedException("cooling down until " + st.nextAllowedAt.get(), st.nextAllowedAt.get() - now);
        }

        AccessToken t = issueOnce(baseUrl, appKey, appSecret);
        st.token = t;
        return t;
    }
  }

  private static AccessToken issueOnce(String baseUrl, String appKey, String appSecret) {
    try {
        var uri  = URI.create(baseUrl + "/oauth2/token");
        String form = "grant_type=client_credentials"
            + "&appkey="        + URLEncoder.encode(appKey, StandardCharsets.UTF_8)
            + "&appsecretkey="  + URLEncoder.encode(appSecret, StandardCharsets.UTF_8)
            + "&scope=oob";

        var req = HttpRequest.newBuilder(uri)
            .header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();

        var res  = HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString());
        int sc   = res.statusCode();
        String body = res.body();

        // ★ 1분 1건 제한: 403/429 + IGW00201 → Retry-After(초) 있으면 존중, 없으면 60s 기본
        if ((sc == 403 || sc == 429) && body != null && body.contains("IGW00201")) {
        long raMs = parseRetryAfterMs(res.headers().firstValue("Retry-After").orElse(null));
        if (raMs <= 0) raMs = 60_000L;
        return rateLimitAndThrow(appKey, appSecret, body, raMs);
        }

        if (sc != 200) {
        throw new RuntimeException("DB AccessToken 발급 실패: HTTP " + sc + " " + body);
        }

        var json = M.readTree(body);

        // ★ 응답 토큰: access_token 우선. 일부 문서/환경에서 token/approval_key가 있을 수 있으니 폴백 허용
        String token = optText(json, "access_token",
                    optText(json, "token",
                    optText(json, "approval_key", null)));
        if (token == null || token.isEmpty()) {
        throw new RuntimeException("DB AccessToken 발급 실패: 토큰 필드 없음 " + body);
        }

        // ★ 유효기간: expires_in(표준) → 없으면 expire_in(문서 표기) 폴백
        long expires = optLong(json, "expires_in", optLong(json, "expire_in", 86400L));

        return new AccessToken(token, expires, System.currentTimeMillis());
    } catch (RateLimitedException rle) {
        throw rle;
    } catch (Exception e) {
        throw new RuntimeException("DB증권 토큰 발급 실패", e);
    }
  }

  private static AccessToken rateLimitAndThrow(String appKey, String appSecret, String body, long cooldownMs) {
    String mapKey = appKey + "|" + appSecret;
    State st = STATES.computeIfAbsent(mapKey, k -> new State());
    long until = System.currentTimeMillis() + cooldownMs;
    st.nextAllowedAt.set(until);
    throw new RateLimitedException("DB AccessToken rate limited (IGW00201): " + body, cooldownMs);
  }

  private static long parseRetryAfterMs(String v) {
    if (v == null || v.isBlank()) return 0L;
    try { return Long.parseLong(v.trim()) * 1000L; } catch (NumberFormatException ignore) { return 0L; }
  }

  private static String optText(JsonNode j, String k, String def) {
    var n = j.get(k);
    return (n == null || n.isNull()) ? def : n.asText();
  }
  private static long optLong(JsonNode j, String k, long def) {
    var n = j.get(k);
    return (n == null || n.isNull()) ? def : n.asLong();
  }
}
