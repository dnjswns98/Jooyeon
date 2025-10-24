package com.jooyeon.market.candle.service;

import com.jooyeon.market.candle.config.CandleProps;
import com.jooyeon.market.candle.dto.CandleDto;
import com.jooyeon.market.candle.io.CandleReader;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

@Service
public class CandleService {

    private final CandleReader reader;
    private final CandleProps props;

    public CandleService(CandleReader reader, CandleProps props) {
        this.reader = reader;
        this.props = props;
    }

     /** 하위호환: 과거 cutoff 대신 항상 “현재 시각(ms)” 반환 */
    public long cutoffMillis() {
        return System.currentTimeMillis();
    }

    /** now 기준 배치 로드 */
    public List<CandleDto> loadHistory(String symbol, String tf,
                                       Long from, Integer limit, Boolean includePartial) {
        final long now = System.currentTimeMillis();
        final long fromOrDefault = (from != null)
                ? from
                : Instant.ofEpochMilli(now)
                         .minus(props.defaults.lookbackDays, ChronoUnit.DAYS)
                         .toEpochMilli();
        final int lim = (limit != null ? limit : props.defaults.limit);
        final boolean partial = (includePartial != null ? includePartial : false);
        return reader.load(symbol, tf, fromOrDefault, now, lim, partial);
    }

    /** now 기준 전체 스캔(NDJSON) */
    public void scanAll(String symbol, String tf,
                        Long from, Boolean includePartial,
                        Consumer<CandleDto> sink) {
        final long now = System.currentTimeMillis();
        final long fromOrDefault = (from != null) ? from : 0L;
        final boolean partial = (includePartial != null ? includePartial : false);
        reader.scan(symbol, tf, fromOrDefault, now, partial, sink);
    }



    public List<CandleDto> loadPageBack(String symbol, String tf,
                                        long toExclusiveMs, int count, boolean includePartial) {
        final long tfMs = timeframeToMillis(tf);
        // TF별 여유 버퍼(휴장/누락 보정): 분/D/W/M/Y 각각 다르게 설정
        final int oversample = computeOversample(count, tf);
        final long span = Math.max(tfMs * oversample, tfMs); // 최소 1틱 이상
        final long fromMs = Math.max(0L, toExclusiveMs - span);

        // 일단 많이 읽어 온 뒤 정렬/슬라이스
        List<CandleDto> bulk = reader.load(symbol, tf, fromMs, toExclusiveMs, oversample, includePartial);
        if (bulk == null) bulk = Collections.emptyList();

        bulk.sort(Comparator.comparingLong(CandleDto::windowStart)); // 오름차순

        // 상한 미만만 남기고, 뒤에서 count개 슬라이스
        List<CandleDto> filtered = new ArrayList<>();
        for (CandleDto c : bulk) {
            if (c.windowStart() < toExclusiveMs) filtered.add(c);
        }
        int n = filtered.size();
        if (n <= count) return filtered;
        return filtered.subList(n - count, n); // 뒤에서 count개
    }

    private static int computeOversample(int count, String tf) {
        if (tf == null) return Math.max(count * 3, 90);
        String t = tf.trim();
        // 대문자/소문자 혼용 대비
        switch (t) {
            case "1m": case "5m": case "15m": case "30m": case "60m":
                // 분봉: 장중 공백/휴장 보정 필요, 기본 ×3
                return Math.max(count * 3, 120);
            case "D": case "1d": case "1D":
                // 일봉: 휴일 보정, ×3 유지
                return Math.max(count * 3, 120);
            case "W": case "1w": case "1W":
                // 주봉: ×2면 충분
                return Math.max(count * 2, 60);
            case "M": case "1mo": case "1MO": case "M1":
                // 월봉: 결측 적음, ×2로 축소
                return Math.max(count * 2, 48);
            case "Y": case "1y": case "1Y":
                // 연봉: 매우 드문 결측, ×1.5
                return Math.max((int)Math.ceil(count * 1.5), 24);
            default:
                return Math.max(count * 3, 90);
        }
    }

    public void scanPageBackNdjson(String symbol, String tf,
                                   long toExclusiveMs, int count, boolean includePartial,
                                   Consumer<CandleDto> sink) {
        List<CandleDto> page = loadPageBack(symbol, tf, toExclusiveMs, count, includePartial);
        for (CandleDto c : page) sink.accept(c);
    }

    // ── TF 파서(1s/1m/5m/1h/1d/1w/1M/1Y 등) ─────────────────────────────
    private static long timeframeToMillis(String tf) {
        if (tf == null) return 60_000L;
        String s = tf.trim().toLowerCase(Locale.ROOT);
        // 숫자+단위
        // 예: 1s, 15m, 1h, 1d, 1w
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)([smhdw])$").matcher(s);
        if (m.matches()) {
            long n = Long.parseLong(m.group(1));
            switch (m.group(2)) {
                case "s": return n * 1000L;
                case "m": return n * 60_000L;
                case "h": return n * 3_600_000L;
                case "d": return n * 86_400_000L;
                case "w": return n * 7L * 86_400_000L;
            }
        }
        // 월/년 봉 축약(일반적으로 평균치가 아닌 "슬라이스"용 윈도우 길이로만 사용)
        if (s.endsWith("m") && (s.equals("1m") || s.equals("3m") || s.equals("6m"))) {
            int n = Integer.parseInt(s.substring(0, s.length()-1));
            return n * 30L * 86_400_000L; // 대략치(oversample이 보정)
        }
        if (s.endsWith("y")) {
            int n = Integer.parseInt(s.substring(0, s.length()-1));
            return n * 365L * 86_400_000L; // 대략치
        }
        return 60_000L;
    }

    // 문자열/숫자 혼용 "to" 파서(ISO-8601 또는 epoch ms)
    public static long parseToMillis(String to) {
        if (to == null || to.isEmpty()) return System.currentTimeMillis();
        try {
            // 숫자면 ms로 취급(자리수 < 1e12면 초로 간주)
            long n = Long.parseLong(to);
            if (n < 1_000_000_000_000L) n *= 1000L;
            return n;
        } catch (NumberFormatException ignore) {
            return Instant.parse(to).toEpochMilli(); // ISO-8601
        }
    }
}
