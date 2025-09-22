package com.jooyeon.market.ingester;

import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class Util {
  private static final DateTimeFormatter DTF_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
  private static final DateTimeFormatter DTF_TIME = DateTimeFormatter.ofPattern("HHmmss");
  private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

  public static long parseBestEffort(String yyyymmdd, String hhmmss) {
    LocalDate d = (yyyymmdd != null && !yyyymmdd.isBlank())
        ? LocalDate.parse(yyyymmdd, DTF_DATE)
        : LocalDate.now(ZONE);

    LocalTime t = (hhmmss != null && !hhmmss.isBlank())
        ? LocalTime.parse(hhmmss, DTF_TIME)
        : LocalTime.now(ZONE);

    return LocalDateTime.of(d, t)
        .atZone(ZONE)
        .toInstant()
        .toEpochMilli();
  }

  public static long parseYmdHms(String yyyymmdd, String hhmmss) {
    LocalDate d = LocalDate.parse(yyyymmdd, DTF_DATE);
    LocalTime t = LocalTime.parse(hhmmss, DTF_TIME);
    return LocalDateTime.of(d, t).atZone(ZONE).toInstant().toEpochMilli();
  }

  public static long parseTodayTs(String hhmmssmmm) {
    String base = (hhmmssmmm.length()>6) ? "HHmmssSSS" : "HHmmss";
    String today = LocalDate.now(ZONE).format(DateTimeFormatter.BASIC_ISO_DATE);
    var ldt = LocalDateTime.parse(today + hhmmssmmm, DateTimeFormatter.ofPattern("yyyyMMdd" + base));
    return ldt.atZone(ZONE).toInstant().toEpochMilli();
  }

  public static List<String> loadSymbols(String filePath) {
    if (filePath == null || filePath.isBlank()) {
      throw new IllegalArgumentException("SYMBOLS_FILE ?˜ê²½ë³€?˜ì— txt ?Œì¼ ê²½ë¡œë¥?ì§€?•í•˜?¸ìš”.");
    }

    boolean numericOnly = Boolean.parseBoolean(env("SYMBOLS_NUMERIC_ONLY", "false"));
    List<String> symbols = new ArrayList<>();

    try {
      for (String raw : Files.readAllLines(Path.of(filePath))) {
        if (raw == null) continue;
        String s = raw.trim();
        if (s.isEmpty()) continue;
        if (s.startsWith("#")) continue; // ì£¼ì„

        if (numericOnly) {
          if (s.matches("^\\d{6}$")) { // 6?ë¦¬ ?«ìë§?
            symbols.add(s);
          }
        } else {
          symbols.add(s);
        }
      }
    } catch (IOException e) {
      throw new RuntimeException("?¬ë³¼ ?Œì¼ ?½ê¸° ?¤íŒ¨: " + filePath, e);
    }

    // ì¤‘ë³µ ?œê±° + ?œì„œ ? ì?
    return new ArrayList<>(new LinkedHashSet<>(symbols));
  }

  private static String env(String k, String d) {
    String v = System.getenv(k);
    return v == null ? d : v;
  }
}
