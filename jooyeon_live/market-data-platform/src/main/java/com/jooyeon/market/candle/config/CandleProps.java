package com.jooyeon.market.candle.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "candles")
public class CandleProps {
    public Hdfs hdfs = new Hdfs();
    public String timezone = "Asia/Seoul";
    public Defaults defaults = new Defaults();

    public static class Hdfs {
        public String uri = "hdfs://hdfs-name:8020";   // fs.defaultFS 대체
        public String root = "/lake/candles.krw";      // 저장 루트
    }
    public static class Defaults {
        public int lookbackDays = 5;   // from 없을 때 기본 조회 기간
        public int limit = 2000;       // 기본 최대 개수(배치 조회용)
    }
}
