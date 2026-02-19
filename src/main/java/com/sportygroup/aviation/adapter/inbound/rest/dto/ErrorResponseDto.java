package com.sportygroup.aviation.adapter.inbound.rest.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Value;

import java.time.Instant;

@Value
@Builder
@Schema(description = "Error response")
public class ErrorResponseDto {

    @Schema(description = "Timestamp of the error", example = "2026-02-19T12:00:00Z")
    Instant timestamp;

    @Schema(description = "HTTP status code", example = "404")
    int status;

    @Schema(description = "Error type", example = "Not Found")
    String error;

    @Schema(description = "Error message", example = "Airport not found for code: ZZZZ")
    String message;

    @Schema(description = "Request path", example = "/api/v1/airports/ZZZZ")
    String path;

    @Schema(description = "Correlation ID for tracing", example = "550e8400-e29b-41d4-a716-446655440000")
    String correlationId;
}
