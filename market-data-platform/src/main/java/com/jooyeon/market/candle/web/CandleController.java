package com.jooyeon.market.candle.web;

import com.jooyeon.market.candle.dto.CandleDto;
import com.jooyeon.market.candle.service.CandleService;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonGenerator;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/stock/candles")
public class CandleController {

    private final CandleService candleService;
    private final JsonFactory jsonFactory = new  JsonFactory();

    @GetMapping("/cutoff")
    public Map<String, Long> cutoff() {
        return Map.of("cutoff", candleService.cutoffMillis());
    }

    /** NDJSON 전체 스트리밍: from(기본 0) → now */
    @GetMapping(value = "/stream", produces = "application/x-ndjson")
    public StreamingResponseBody stream(
            @RequestParam String symbol,
            @RequestParam String tf,
            @RequestParam(required = false) Long from,             // 기본: 0부터
            @RequestParam(required = false) Boolean includePartial // 기본: false
    ) {
        return (OutputStream os) -> {
            try (JsonGenerator gen = jsonFactory.createGenerator(os)) {
                candleService.scanAll(symbol, tf, from, includePartial, c -> {
                    try {
                        gen.writeStartObject();
                        gen.writeStringField("symbol", c.symbol());
                        gen.writeStringField("timeframe", c.timeframe());
                        gen.writeNumberField("windowStart", c.windowStart());
                        gen.writeNumberField("windowEnd", c.windowEnd());
                        gen.writeNumberField("open", c.open());
                        gen.writeNumberField("high", c.high());
                        gen.writeNumberField("low", c.low());
                        gen.writeNumberField("close", c.close());
                        gen.writeNumberField("volume", c.volume());
                        gen.writeBooleanField("isFinal", c.isFinal());
                        gen.writeNumberField("wm", c.wm());
                        gen.writeEndObject();
                        gen.writeRaw('\n');
                        gen.flush();
                    } catch (Exception ignored) {}
                });
                gen.flush();
            }
        };
    }



    @GetMapping("/page")
    public List<Map<String, Object>> page(
            @RequestParam String symbol,
            @RequestParam String tf,
            @RequestParam String to,
            @RequestParam int count,
            @RequestParam(required = false, defaultValue = "false") boolean includePartial
    ) {
        long toMs = CandleService.parseToMillis(to);
        List<CandleDto> rows = candleService.loadPageBack(symbol, tf, toMs, count, includePartial);
        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (CandleDto c : rows) {
            out.add(Map.ofEntries(
                Map.entry("symbol", c.symbol()),
                Map.entry("timeframe", c.timeframe()),
                Map.entry("windowStart", c.windowStart()),
                Map.entry("windowEnd", c.windowEnd()),
                Map.entry("open", c.open()),
                Map.entry("high", c.high()),
                Map.entry("low", c.low()),
                Map.entry("close", c.close()),
                Map.entry("volume", c.volume()),
                Map.entry("isFinal", c.isFinal()),
                Map.entry("wm", c.wm())
            ));
        }
        return out;
    }

    // NDJSON 버전(원하면 스트리밍으로 받기)
    @GetMapping(value = "/page-ndjson", produces = "application/x-ndjson")
    public StreamingResponseBody pageNdjson(
            @RequestParam String symbol,
            @RequestParam String tf,
            @RequestParam String to,
            @RequestParam int count,
            @RequestParam(required = false, defaultValue = "false") boolean includePartial
    ) {
        long toMs = CandleService.parseToMillis(to);
        return (OutputStream os) -> {
            try (JsonGenerator gen = jsonFactory.createGenerator(os)) {
                candleService.scanPageBackNdjson(symbol, tf, toMs, count, includePartial, c -> {
                    try {
                        gen.writeStartObject();
                        gen.writeStringField("symbol", c.symbol());
                        gen.writeStringField("timeframe", c.timeframe());
                        gen.writeNumberField("windowStart", c.windowStart());
                        gen.writeNumberField("windowEnd", c.windowEnd());
                        gen.writeNumberField("open", c.open());
                        gen.writeNumberField("high", c.high());
                        gen.writeNumberField("low", c.low());
                        gen.writeNumberField("close", c.close());
                        gen.writeNumberField("volume", c.volume());
                        gen.writeBooleanField("isFinal", c.isFinal());
                        gen.writeNumberField("wm", c.wm());
                        gen.writeEndObject();
                        gen.writeRaw('\n');
                        gen.flush();
                    } catch (Exception ignored) {}
                });
                gen.flush();
            }
        };
    }
}
