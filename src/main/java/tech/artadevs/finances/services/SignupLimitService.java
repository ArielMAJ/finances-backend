package tech.artadevs.finances.services;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tech.artadevs.finances.exception.TooManyAttemptsException;

/**
 * Stops who creates accounts without end, or tries many emails to find out which ones have an account. It also counts
 * the tries that fail.
 */
@Service
public class SignupLimitService {
    private static final Duration WINDOW = Duration.ofHours(1);

    private final AttemptCounter counter;
    private final int limit;

    public SignupLimitService(AttemptCounter counter, @Value("${limits.signups-per-hour}") int limit) {
        this.counter = counter;
        this.limit = limit;
    }

    public void count(String address) {
        if (counter.add("signup:" + address, WINDOW) > limit)
            throw new TooManyAttemptsException("Too many new accounts. Try again later.", WINDOW);
    }
}
