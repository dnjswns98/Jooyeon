package com.jooyeon.market.candle.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

  // 환경변수 FRONT_ORIGIN 여러 개 가능 → 콤마로 분리해서 지정 가능
  @Value("${front.origins:http://localhost:5173,http://localhost:5174,http://localhost:9001,https://j13d205.p.ssafy.io,https://j13d205a.p.ssafy.io}")
  private String[] frontOrigins;

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/stock/**")
        .allowedOrigins(frontOrigins)          // ✅ 배열로 처리
        .allowedMethods("GET", "HEAD", "OPTIONS")
        .allowedHeaders("*")
        .exposedHeaders("Content-Type")
        .allowCredentials(false)
        .maxAge(3600);

      registry.addMapping("/chart/**")
        .allowedOrigins(frontOrigins)          // ✅ 배열로 처리
        .allowedMethods("GET", "HEAD", "OPTIONS")
        .allowedHeaders("*")
        .exposedHeaders("Content-Type")
        .allowCredentials(false)
        .maxAge(3600);
  }
}