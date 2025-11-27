package jooyeon.application.kis.service;

import jooyeon.common.ratelimit.SimpleRateLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class KisQuoteClient {

    private final RestTemplate rt;
    private final KisApiProperties props;
    private final KisTokenService tokenService;
    private final SimpleRateLimiter limiter;

    /** KIS inquire-price 호출 후 output.hts_avls(Long) 반환 */
    public Long getMarketCapHtsAvls(String stockCode) {
        var cred  = props.credentials().get(0);
        var token = tokenService.getValidToken(cred.key(), cred.secret());

        limiter.acquire();

        var url = UriComponentsBuilder.fromUriString(props.baseUrl())
                .path("/uapi/domestic-stock/v1/quotations/inquire-price")
                .queryParam("fid_cond_mrkt_div_code", "J")
                .queryParam("fid_input_iscd", stockCode) // ★ 종목코드 6자리
                .build(true)
                .toUri();

        var headers = new HttpHeaders();
        headers.set("appkey", cred.key());
        headers.set("appsecret", cred.secret());
        headers.set(HttpHeaders.AUTHORIZATION, token.getTokenType() + " " + token.getAccessToken());
        headers.set("tr_id", "FHKST01010100");
        headers.set("custtype", "P");

        var req = new HttpEntity<>(headers);
        ResponseEntity<Map<String, Object>> res = rt.exchange(
                url, HttpMethod.GET, req, new ParameterizedTypeReference<>() {}
        );

        Map<String, Object> body = res.getBody();
        if (body == null) return null;

        Object outputObj = body.get("output");
        if (!(outputObj instanceof Map)) return null;
        @SuppressWarnings("unchecked")
        Map<String, Object> out = (Map<String, Object>) outputObj;

        String avlsStr = Objects.toString(out.get("hts_avls"), null);
        if (avlsStr == null || avlsStr.isBlank()) return null;

        try {
            return Long.parseLong(avlsStr);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public Long getCurrentPrice(String stockCode) {
        var cred  = props.credentials().get(0);
        var token = tokenService.getValidToken(cred.key(), cred.secret());

        limiter.acquire();

        var url = UriComponentsBuilder.fromUriString(props.baseUrl())
                .path("/uapi/domestic-stock/v1/quotations/inquire-price")
                .queryParam("fid_cond_mrkt_div_code", "J")
                .queryParam("fid_input_iscd", stockCode) // ★ 종목코드 6자리
                .build(true)
                .toUri();

        var headers = new HttpHeaders();
        headers.set("appkey", cred.key());
        headers.set("appsecret", cred.secret());
        headers.set(HttpHeaders.AUTHORIZATION, token.getTokenType() + " " + token.getAccessToken());
        headers.set("tr_id", "FHKST01010100");
        headers.set("custtype", "P");

        var req = new HttpEntity<>(headers);
        ResponseEntity<Map<String, Object>> res = rt.exchange(
                url, HttpMethod.GET, req, new ParameterizedTypeReference<>() {}
        );

        Map<String, Object> body = res.getBody();
        if (body == null) return null;

        Object outputObj = body.get("output");
        if (!(outputObj instanceof Map)) return null;
        @SuppressWarnings("unchecked")
        Map<String, Object> out = (Map<String, Object>) outputObj;

        String priceStr = Objects.toString(out.get("stck_prpr"), null);
        if (priceStr == null || priceStr.isBlank()) return null;

        try {
            return Long.parseLong(priceStr);
        } catch (NumberFormatException e) {
            return null;
        }
    }

}