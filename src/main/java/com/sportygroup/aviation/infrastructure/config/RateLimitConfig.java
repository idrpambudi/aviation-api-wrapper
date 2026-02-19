package com.sportygroup.aviation.infrastructure.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "aviation.rate-limit")
@Getter
@Setter
public class RateLimitConfig {

    private ClientConfig client = new ClientConfig();
    private EndpointConfig endpoint = new EndpointConfig();

    @Getter
    @Setter
    public static class ClientConfig {
        private int requestsPerMinute = 100;
    }

    @Getter
    @Setter
    public static class EndpointConfig {
        private int requestsPerHour = 800;
    }
}
