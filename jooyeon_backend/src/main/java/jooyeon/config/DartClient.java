package jooyeon.config;

import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import jooyeon.application.dart.service.DartApiProperties;

import java.net.URI;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DartClient {

    private final RestTemplate restTemplate;
    private final DartApiProperties props;

    /**
     * DART 공시 목록 API 호출 (응답 JSON을 Map 그대로 반환)
     */
    public ResponseEntity<Map<String, Object>> fetchListJson(
            String corpCode,
            String bgn_de,
            String end_de,
            String sort,
            String sort_mth,
            String page_no
    ) {
        String base = (props.baseUrl() == null || props.baseUrl().isBlank())
                ? "https://opendart.fss.or.kr/api"
                : props.baseUrl();

        UriComponentsBuilder ucb = UriComponentsBuilder.fromUriString(base)
                .path("/list.json")
                .queryParam("crtfc_key", props.key())   // 문서에 따라 파라미터명이 'crtfc_key' 입니다
                .queryParam("corp_code", corpCode);

        // 선택적 파라미터는 값이 있으면만 추가
        if (StringUtils.hasText(bgn_de))  ucb.queryParam("bgn_de", bgn_de);
        if (StringUtils.hasText(end_de))  ucb.queryParam("end_de", end_de);
        if (StringUtils.hasText(sort))    ucb.queryParam("sort", sort);
        if (StringUtils.hasText(sort_mth))ucb.queryParam("sort_mth", sort_mth);
        if (StringUtils.hasText(page_no)) ucb.queryParam("page_no", page_no);

        URI uri = ucb.build(true).toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(java.util.List.of(MediaType.APPLICATION_JSON));
        HttpEntity<Void> req = new HttpEntity<>(headers);

        try {
            ResponseEntity<Map<String, Object>> res = restTemplate.exchange(
                    uri, HttpMethod.GET, req, new ParameterizedTypeReference<>() {}
            );
            return res; // 상태코드/헤더/바디 그대로 전달 가능
        } catch (HttpStatusCodeException e) {
            // DART 오류 응답 바디를 그대로 전달
            Map<String, Object> body = null;
            try {
                body = new com.fasterxml.jackson.databind.ObjectMapper()
                        .readValue(e.getResponseBodyAsByteArray(), new com.fasterxml.jackson.core.type.TypeReference<>() {});
            } catch (Exception ignored) {}
            return ResponseEntity
                    .status(e.getStatusCode())
                    .body(body);
        }
    }
}