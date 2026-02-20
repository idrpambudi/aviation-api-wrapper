package com.sportygroup.aviation.domain.model;

/**
 * Represents the three possible outcomes of a cache lookup:
 * <ul>
 *     <li>{@link Found} - the airport was found in cache (positive hit)</li>
 *     <li>{@link NotFound} - the code is known to not exist (negative hit)</li>
 *     <li>{@link Miss} - the code is not in the cache at all</li>
 * </ul>
 */
public sealed interface CacheLookupResult {

    record Found(Airport airport) implements CacheLookupResult {}

    record NotFound() implements CacheLookupResult {}

    record Miss() implements CacheLookupResult {}
}
