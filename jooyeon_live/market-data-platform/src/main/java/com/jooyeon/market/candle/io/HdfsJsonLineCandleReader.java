package com.jooyeon.market.candle.io;

import com.jooyeon.market.candle.config.CandleProps;
import com.jooyeon.market.candle.dto.CandleDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.fs.FSDataInputStream;
import org.apache.hadoop.fs.FileSystem;
import org.apache.hadoop.fs.LocatedFileStatus;
import org.apache.hadoop.fs.Path;               
import org.apache.hadoop.fs.RemoteIterator;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

@Component
public class HdfsJsonLineCandleReader implements CandleReader {

    private final ObjectMapper mapper = new ObjectMapper();
    private final FileSystem fs;
    private final String root;
    private final ZoneId zone;

    private static final DateTimeFormatter HH_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd/HH");

    public HdfsJsonLineCandleReader(CandleProps props) throws IOException {
        this.root = props.hdfs.root;
        this.zone = ZoneId.of(props.timezone);

        Configuration conf = new Configuration();
        // 컨테이너에 core-site.xml/hdfs-site.xml이 있을 경우 자동 인식.
        // 없을 때도 붙도록 보강:
        conf.set("fs.defaultFS", props.hdfs.uri);

        this.fs = FileSystem.get(conf);
    }

    @Override
    public List<CandleDto> load(String symbol, String tf, long from, long until, int limit, boolean includePartial) {
        List<Path> files = listCandidateFiles(symbol, tf, from, until);
        Map<Long, CandleDto> byWe = new HashMap<>(Math.min(limit * 2, 10000));

        for (Path p : files) {
            if (byWe.size() >= limit) break;
            try (FSDataInputStream in = fs.open(p);
                 BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 64 * 1024)) {
                String line;
                while ((line = br.readLine()) != null) {
                    JsonNode n = mapper.readTree(line);
                    long we = n.get("windowEnd").asLong();
                    if (we < from || we >= until) continue;

                    boolean isFinal = n.get("isFinal").asBoolean();
                    if (!includePartial && !isFinal) continue;

                    CandleDto c = new CandleDto(
                            n.get("symbol").asText(),
                            n.get("timeframe").asText(),
                            n.get("open").asLong(),
                            n.get("high").asLong(),
                            n.get("low").asLong(),
                            n.get("close").asLong(),
                            n.get("volume").asLong(),
                            n.get("windowStart").asLong(),
                            we,
                            isFinal,
                            n.has("wm") ? n.get("wm").asLong() : 0L
                    );

                    byWe.put(we, c); // 같은 windowEnd 최신값으로 업서트
                    if (byWe.size() >= limit) break;
                }
            } catch (IOException ignore) {}
        }

        List<Long> keys = new ArrayList<>(byWe.keySet());
        Collections.sort(keys);
        List<CandleDto> out = new ArrayList<>(Math.min(keys.size(), limit));
        for (Long k : keys) {
            out.add(byWe.get(k));
            if (out.size() >= limit) break;
        }
        return out;
    }

    @Override
    public void scan(String symbol, String tf, long from, long until, boolean includePartial, Consumer<CandleDto> sink) {
        List<Path> files = listCandidateFiles(symbol, tf, from, until);
        Map<Long, CandleDto> buf = new HashMap<>(50000);

        for (Path p : files) {
            try (FSDataInputStream in = fs.open(p);
                 BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 64 * 1024)) {
                String line;
                while ((line = br.readLine()) != null) {
                    JsonNode n = mapper.readTree(line);
                    long we = n.get("windowEnd").asLong();
                    if (we < from || we >= until) continue;

                    boolean isFinal = n.get("isFinal").asBoolean();
                    if (!includePartial && !isFinal) continue;

                    CandleDto c = new CandleDto(
                            n.get("symbol").asText(),
                            n.get("timeframe").asText(),
                            n.get("open").asLong(),
                            n.get("high").asLong(),
                            n.get("low").asLong(),
                            n.get("close").asLong(),
                            n.get("volume").asLong(),
                            n.get("windowStart").asLong(),
                            we,
                            isFinal,
                            n.has("wm") ? n.get("wm").asLong() : 0L
                    );

                    buf.put(we, c);
                    if (buf.size() >= 50_000) {
                        flushOrdered(buf, sink);
                        buf.clear();
                    }
                }
            } catch (IOException ignore) {}
        }
        flushOrdered(buf, sink);
    }

    private void flushOrdered(Map<Long, CandleDto> buf, Consumer<CandleDto> sink) {
        if (buf.isEmpty()) return;
        List<Long> keys = new ArrayList<>(buf.keySet());
        Collections.sort(keys);
        for (Long k : keys) sink.accept(buf.get(k));
    }

    private List<Path> listCandidateFiles(String symbol, String tf, long from, long until) {
        List<Path> out = new ArrayList<>(1024);
        // B) flink charts:   {root}/charts/{tf}/{symbol}/yyyy/MM/dd/HH/part-*
        List<Path> bases = new ArrayList<>(2);
        bases.add(new Path(String.format("%s/charts/%s/%s", root, tf, symbol)));

        for (Path baseDir : bases) {
            try {
                if (!fs.exists(baseDir)) continue;
                RemoteIterator<LocatedFileStatus> it = fs.listFiles(baseDir, true); // 재귀 스캔
                while (it.hasNext()) {
                    LocatedFileStatus st = it.next();
                    if (!st.isFile()) continue;
                    String name = st.getPath().getName();
                    // Flink 최종 파일과 in-progress 파일 모두 허용
                    if (name.startsWith("part-") || name.startsWith(".part-") || name.endsWith(".jsonl")) {
                        out.add(st.getPath());
                    }
                }
            } catch (IOException ignore) {}
        }

        // 선택: 경로 문자열 기준 정렬(안전)
        out.sort(Comparator.comparing(Path::toString));
        return out;
    }
}
