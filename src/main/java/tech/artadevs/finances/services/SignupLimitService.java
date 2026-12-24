package tech.artadevs.finances.services;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import tech.artadevs.finances.exception.TooManyAttemptsException;

/**
 * Stops who creates accounts without end, or tries many emails to find out which ones have an account. It also counts
 * the tries that fail.
 */
@Service
public class SignupLimitService {
    private static final Duration WINDOW = Duration.ofHours(1);

    private final int limit;
    private final Cache<String, AtomicInteger> tries = Caffeine.newBuilder()
            .expireAfterWrite(WINDOW)
            .maximumSize(100_000)
            .build();

    public SignupLimitService(@Value("${limits.signups-per-hour}") int limit) {
        this.limit = limit;
    }

    public void count(String address) {
        if (tries.get(address, unused -> new AtomicInteger()).incrementAndGet() > limit)
            throw new TooManyAttemptsException("Too many new accounts. Try again later.", WINDOW);
    }
}
