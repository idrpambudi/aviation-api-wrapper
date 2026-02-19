package com.sportygroup.aviation.domain.exception;

public class AirportNotFoundException extends RuntimeException {
    public AirportNotFoundException(String code) {
        super("Airport not found for code: " + code);
    }
}
