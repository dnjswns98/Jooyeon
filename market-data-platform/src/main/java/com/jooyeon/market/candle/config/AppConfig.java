package com.jooyeon.market.candle.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(CandleProps.class)
public class AppConfig {
}
