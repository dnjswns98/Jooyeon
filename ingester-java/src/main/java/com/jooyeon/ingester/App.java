package com.jooyeon.ingester;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Autowired;
import com.jooyeon.ingester.service.IngesterService;

@SpringBootApplication
@ConfigurationPropertiesScan
public class App implements CommandLineRunner {
  
  @Autowired
  private IngesterService ingesterService;

  public static void main(String[] args) throws Exception {
    SpringApplication.run(App.class, args);
  }

  @Override
  public void run(String... args) throws Exception {
    ingesterService.startIngestion();
    Thread.currentThread().join();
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
