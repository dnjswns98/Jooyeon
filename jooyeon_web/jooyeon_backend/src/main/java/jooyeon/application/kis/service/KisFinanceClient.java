package jooyeon.application.kis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class KisFinanceClient {

    private final RestTemplate rt;
    private final KisTokenService tokenService;
    private final KisApiProperties props;

    // ★ 문서 예시값으로 교체
    private static final String TR_ID_BALANCE = "FHKST66430100";
    private static final String TR_ID_INCOME  = "FHKST66430200";

    public String getBalanceSheet(String fidDivClsCode, String fidInputIscd) {
        var cred  = props.credentials().get(0);
        var token = tokenService.getValidTokenFromFirstCredential();

        String url = UriComponentsBuilder.fromUriString(props.baseUrl())
                .path("/uapi/domestic-stock/v1/finance/balance-sheet")
                .queryParam("fid_cond_mrkt_div_code", "J")
                .queryParam("FID_DIV_CLS_CODE", fidDivClsCode)
                .queryParam("fid_input_iscd", fidInputIscd)
                .build(true)
                .toUriString();


        HttpHeaders headers = new HttpHeaders();
        headers.add("content-type", "application/json; charset=UTF-8");
        headers.add("tr_id", TR_ID_BALANCE);
        headers.add("appkey", cred.key());
        headers.add("appsecret", cred.secret());
        headers.add("authorization", token.getTokenType() + " " + token.getAccessToken());
        headers.add("custtype", "P");
        headers.setAccept(MediaType.parseMediaTypes("application/json"));

        ResponseEntity<String> resp = rt.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), String.class);
        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new IllegalStateException("KIS balance-sheet 실패: " + resp.getStatusCode());
        }
        return resp.getBody();
    }

    public String getIncomeStatement(String fidDivClsCode, String fidInputIscd) {
        var cred  = props.credentials().get(0);
        var token = tokenService.getValidTokenFromFirstCredential();

        String url = UriComponentsBuilder.fromUriString(props.baseUrl())
                .path("/uapi/domestic-stock/v1/finance/income-statement")
                .queryParam("fid_cond_mrkt_div_code", "J")
                .queryParam("FID_DIV_CLS_CODE", fidDivClsCode)
                .queryParam("fid_input_iscd", fidInputIscd)
                .build(true)
                .toUriString();

        HttpHeaders headers = new HttpHeaders();
        headers.add("content-type", "application/json; charset=UTF-8");
        headers.add("tr_id", TR_ID_INCOME);
        headers.add("appkey", cred.key());
        headers.add("appsecret", cred.secret());
        headers.add("authorization", token.getTokenType() + " " + token.getAccessToken());
        headers.add("custtype", "P");
        headers.setAccept(MediaType.parseMediaTypes("application/json"));
        log.info("[KIS][income] url={} tr_id={} unit={} stock_code={} baseUrl={}",
                url, TR_ID_INCOME, fidDivClsCode, fidInputIscd, props.baseUrl());

        log.info("[KIS][income] appkey(hash)={} authType={}",
                cred.key().substring(Math.max(0, cred.key().length()-6)),
                token.getTokenType());
        ResponseEntity<String> resp = rt.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), String.class);
        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new IllegalStateException("KIS income-statement 실패: " + resp.getStatusCode());
        }
        return resp.getBody();
    }
}