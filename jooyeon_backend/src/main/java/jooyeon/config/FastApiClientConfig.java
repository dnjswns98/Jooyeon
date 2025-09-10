package jooyeon.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class FastApiClientConfig {

    @Bean(name = "fastApiRestClient")
    RestClient fastApiRestClient(
            RestClient.Builder builder,
            @Value("${simulation.fastapi.base-url}") String baseUrl,
            @Value("${simulation.fastapi.connect-timeout:3000}") long connectTimeoutMs,
            @Value("${simulation.fastapi.read-timeout:5000}") long readTimeoutMs
    ) {
        var factory = new HttpComponentsClientHttpRequestFactory();
        factory.setConnectTimeout((int) connectTimeoutMs);
        factory.setReadTimeout((int) readTimeoutMs);

        return builder
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }
}
