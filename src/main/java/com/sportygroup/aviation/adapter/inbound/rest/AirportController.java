package com.sportygroup.aviation.adapter.inbound.rest;

import com.sportygroup.aviation.adapter.inbound.rest.dto.AirportResponseDto;
import com.sportygroup.aviation.adapter.inbound.rest.dto.ErrorResponseDto;
import com.sportygroup.aviation.adapter.inbound.rest.mapper.AirportDtoMapper;
import com.sportygroup.aviation.domain.port.inbound.GetAirportUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/airports")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Airports", description = "Airport lookup by ICAO/IATA code")
public class AirportController {

    private final GetAirportUseCase getAirportUseCase;
    private final AirportDtoMapper airportDtoMapper;

    @GetMapping("/{code}")
    @Operation(
            summary = "Get airport by code",
            description = "Retrieves airport information using an ICAO (e.g., KJFK) or IATA (e.g., ATL) code"
    )
    @ApiResponse(responseCode = "200", description = "Airport found",
            content = @Content(schema = @Schema(implementation = AirportResponseDto.class)))
    @ApiResponse(responseCode = "400", description = "Invalid airport code",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "404", description = "Airport not found",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "429", description = "Rate limit exceeded",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "502", description = "Upstream provider error",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    @ApiResponse(responseCode = "503", description = "Service unavailable (circuit breaker open)",
            content = @Content(schema = @Schema(implementation = ErrorResponseDto.class)))
    public ResponseEntity<AirportResponseDto> getAirport(
            @Parameter(description = "ICAO or IATA airport code", example = "KJFK")
            @PathVariable String code) {

        validateCode(code);

        log.info("Airport lookup request for code: {}", code.toUpperCase().trim());

        var airport = getAirportUseCase.getAirport(code);
        return ResponseEntity.ok(airportDtoMapper.toDto(airport));
    }

    private void validateCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Airport code must not be empty");
        }
        String trimmed = code.trim();
        if (trimmed.length() < 3 || trimmed.length() > 4) {
            throw new IllegalArgumentException("Airport code must be 3-4 characters (IATA or ICAO)");
        }
        if (!trimmed.matches("^[A-Za-z0-9]+$")) {
            throw new IllegalArgumentException("Airport code must contain only alphanumeric characters");
        }
    }
}
