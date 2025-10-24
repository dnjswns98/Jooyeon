package jooyeon.application.kis.service;

import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@Validated
@ConfigurationProperties(prefix = "kis.api")
public record KisApiProperties(
        @NotEmpty String baseUrl,
        @NotEmpty List<Credential> credentials
) {
    public record Credential(
            @NotEmpty String key,
            @NotEmpty String secret
    ) {}
}