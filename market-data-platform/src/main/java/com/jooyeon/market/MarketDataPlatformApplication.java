package com.jooyeon.market;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.jooyeon.market.ingester.service.IngesterService;

/**
 * Market Data Platform - 통합 애플리케이션
 * 
 * 기능:
 * 1. Data Ingester: 한국투자증권, DB증권에서 실시간 주식 데이터 수집 → Kafka
 * 2. Candle API: HDFS에서 캔들 데이터 조회 REST API 제공
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class MarketDataPlatformApplication implements CommandLineRunner {
  
  @Autowired
  private IngesterService ingesterService;

  public static void main(String[] args) throws Exception {
    SpringApplication.run(MarketDataPlatformApplication.class, args);
  }

  @Override
  public void run(String... args) throws Exception {
    // Ingester 시작 (백그라운드에서 실행)
    new Thread(() -> {
      try {
        ingesterService.startIngestion();
        Thread.currentThread().join();
      } catch (Exception e) {
        e.printStackTrace();
      }
    }).start();
    
    System.out.println("🚀 Market Data Platform이 시작되었습니다!");
    System.out.println("📊 Candle API: http://localhost:8085/stock/candles/");
    System.out.println("📈 Data Ingester: 백그라운드에서 실행 중...");
  }

  public static class KisApiKey {
    public String appKey;
    public String appSecret;
    public String custtype; // P / B
  }

  public static class DbApiKey {
    public String appKey;
    public String appSecret;
  }
}
