package tech.artadevs.finances.services;

import java.util.function.Supplier;
import org.springframework.security.core.AuthenticationException;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import tech.artadevs.finances.exception.TooManyAttemptsException;

/**
 * Slows down who tries to guess passwords. The limit by account and address stops guesses at one account, without
 * letting a stranger lock its owner out. The one by address stops the same password being tried on many accounts.
 *
 * It counts in memory, so each instance of the application has its own count.
 */
@Service
public class LoginAttemptService {
    static final int MAX_FAILURES_BY_ACCOUNT = 10;
    static final int MAX_FAILURES_BY_ADDRESS = 100;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final Cache<String, AtomicInteger> failures = Caffeine.newBuilder()
            .expireAfterWrite(WINDOW)
            .maximumSize(100_000)
            .build();

    /** Runs something that checks a password, and counts it when the password is wrong */
    public <T> T guard(String email, String address, Supplier<T> check) {
        checkAllowed(email, address);
        try {
            T result = check.get();
            recordSuccess(email, address);
            return result;
        } catch (AuthenticationException exception) {
            recordFailure(email, address);
            throw exception;
        }
    }

    public void checkAllowed(String email, String address) {
        if (count(accountKey(email, address)) >= MAX_FAILURES_BY_ACCOUNT
                || count(addressKey(address)) >= MAX_FAILURES_BY_ADDRESS)
            throw new TooManyAttemptsException(WINDOW);
    }

    public void recordFailure(String email, String address) {
        increment(accountKey(email, address));
        increment(addressKey(address));
    }

    public void recordSuccess(String email, String address) {
        failures.invalidate(accountKey(email, address));
    }

    private int count(String key) {
        AtomicInteger count = failures.getIfPresent(key);
        return count == null ? 0 : count.get();
    }

    private void increment(String key) {
        failures.get(key, unused -> new AtomicInteger()).incrementAndGet();
    }

    private String accountKey(String email, String address) {
        return "account:" + email.toLowerCase(Locale.ROOT) + "|" + address;
    }

    private String addressKey(String address) {
        return "address:" + address;
    }
}
