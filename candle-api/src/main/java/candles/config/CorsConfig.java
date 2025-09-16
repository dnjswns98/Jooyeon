package candles.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

  // 환경변수 FRONT_ORIGIN로 교체 가능. 기본은 Vite dev 서버
  @Value("${front.origin:http://localhost:5173}")
  private String frontOrigin;

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/api/**")
        .allowedOrigins(frontOrigin)
        .allowedMethods("GET", "HEAD", "OPTIONS")
        .allowedHeaders("*")
        .exposedHeaders("Content-Type")
        .allowCredentials(false)
        .maxAge(3600);
  }
}