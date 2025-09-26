package jooyeon.application.kis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class KisFinanceCacheService {

    private final StringRedisTemplate redis;

    public String getIfPresent(String type, String stockCode) {
        return redis.opsForValue().get(key(type, stockCode));
    }

    public void put(String type, String stockCode, String value, long timeoutSeconds) {
        redis.opsForValue().set(key(type, stockCode), value, timeoutSeconds, TimeUnit.SECONDS);
    }

    public String getIfToday(String type, String fidDivClsCode, String fidInputIscd) {
        HashOperations<String, String, String> h = redis.opsForHash();
        Map<String, String> all = h.entries(key(type, fidDivClsCode, fidInputIscd));
        if (all == null || all.isEmpty()) return null;

        String savedDate = all.get("date");
        String json = all.get("json");
        if (savedDate == null || json == null) return null;
        if (!LocalDate.now().toString().equals(savedDate)) return null;
        if (isError(json)) return null;

        return json;
    }

    public void put(String type, String fidDivClsCode, String fidInputIscd, String json) {
        HashOperations<String, String, String> h = redis.opsForHash();
        String k = key(type, fidDivClsCode, fidInputIscd);
        h.put(k, "json", json);
        h.put(k, "date", LocalDate.now().toString());
    }

    private String key(String type, String stockCode) {
        return "KIS:QUOTE:" + type + ":" + stockCode;
    }

    private String key(String type, String fidDivClsCode, String fidInputIscd) {
        return "KIS:FIN:" + type + ":" + fidDivClsCode + ":" + fidInputIscd;
    }

    private boolean isError(String json) {
        if (json == null) return true;
        return !json.contains("\"rt_cd\":\"0\"");
    }
}