package com.sportygroup.aviation.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Aviation API Wrapper")
                        .version("1.0.0")
                        .description("A production-ready microservice that wraps the AviationAPI "
                                + "to retrieve airport information by ICAO or IATA code. "
                                + "Features caching, circuit breaker, rate limiting, and observability.")
                        .contact(new Contact()
                                .name("Sporty Group")
                                .url("https://github.com/sportygroup")));
    }
}
