package com.autoflow.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "autoflow")
public record AppProperties(
        Jwt jwt,
        Cors cors,
        Kafka kafka,
        Engine engine,
        Http http,
        Ai ai,
        Scheduler scheduler) {

    public record Jwt(String secret, @DefaultValue("1440") long expirationMinutes) {}

    public record Cors(@DefaultValue("http://localhost:5173") List<String> allowedOrigins) {}

    public record Kafka(@DefaultValue("autoflow.executions") String executionTopic) {}

    public record Engine(
            @DefaultValue("2") int defaultRetries,
            @DefaultValue("1000") long retryDelayMs,
            @DefaultValue("30") int maxNodes,
            @DefaultValue("600") long lockTtlSeconds) {}

    public record Http(
            @DefaultValue("false") boolean allowPrivateHosts,
            @DefaultValue("15") int timeoutSeconds,
            @DefaultValue("262144") int maxResponseBytes) {}

    public record Ai(
            @DefaultValue("60") long cacheTtlMinutes,
            @DefaultValue("3") int maxGenerationAttempts) {}

    public record Scheduler(@DefaultValue("30000") long pollIntervalMs) {}
}
