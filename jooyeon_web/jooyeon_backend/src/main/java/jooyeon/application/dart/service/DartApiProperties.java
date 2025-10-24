package jooyeon.application.dart.service;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "dart.api")
public record DartApiProperties(
        @NotBlank String key,
        String baseUrl // 기본값은 클라이언트에서 보정
) {}