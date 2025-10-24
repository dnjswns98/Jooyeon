package com.jooyeon.market.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;

@Configuration
public class OpenApiConfig {

	@Bean
	public OpenAPI marketDataOpenAPI() {
		final Info apiInfo = new Info()
			.title("Market Data Platform API")
			.description("캔들 조회 및 인제스터 제어 API")
			.version("v1")
			.contact(new Contact().name("Jooyeon").email("support@example.com"))
			.license(new License().name("Apache 2.0").url("https://www.apache.org/licenses/LICENSE-2.0.html"));

		return new OpenAPI().info(apiInfo);
	}
}


