package com.jooyeon.ingester.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Kafka kafka,
    Kis kis,
    Db db,
    Plan plan
) {
    public record Kafka(
        String bootstrap,
        Topic topic
    ) {
        public record Topic(
            String trades,
            String quotes
        ) {}
    }
    
    public record Kis(
        String baseUrl,
        String wsUrl,
        int slotsPerSession,
        String keysPath,
        String symbolsFile
    ) {}
    
    public record Db(
        String baseUrl,
        String wsUrl,
        int slotsPerSession,
        String keysPath,
        String symbolsFile
    ) {}
    
    public record Plan(
        int intervalMs,
        boolean withQuotes
    ) {}
}
