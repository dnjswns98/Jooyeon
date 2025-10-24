package jooyeon.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class FastApiClientConfig {

    @Bean(name = "fastApiRestClient")
    RestClient fastApiRestClient(RestClient.Builder builder,
                                 @Value("${simulation.fastapi.base-url}") String baseUrl) {
        return builder.baseUrl(baseUrl).build();
    }
}
