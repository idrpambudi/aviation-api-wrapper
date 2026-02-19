package com.sportygroup.aviation.domain.exception;

public class ProviderUnavailableException extends RuntimeException {
    public ProviderUnavailableException(String providerName, Throwable cause) {
        super("Airport data provider unavailable: " + providerName, cause);
    }
}
