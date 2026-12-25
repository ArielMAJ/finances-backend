package tech.artadevs.finances.services;

import java.time.Duration;
import java.util.Locale;
import java.util.function.Supplier;

import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

import tech.artadevs.finances.exception.TooManyAttemptsException;

/**
 * Slows down who tries to guess passwords. The limit by account and address stops guesses at one account, without
 * letting a stranger lock its owner out. The one by address stops the same password being tried on many accounts.
 */
@Service
public class LoginAttemptService {
    static final int MAX_FAILURES_BY_ACCOUNT = 10;
    static final int MAX_FAILURES_BY_ADDRESS = 100;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final AttemptCounter counter;

    public LoginAttemptService(AttemptCounter counter) {
        this.counter = counter;
    }

    /**
     * Runs something that checks a password. It counts before, and takes it back if the password was right, so that
     * many tries at the same time don't get past the limit.
     */
    public <T> T guard(String email, String address, Supplier<T> check) {
        String byAccount = "account:" + email.toLowerCase(Locale.ROOT) + "|" + address;
        String byAddress = "address:" + address;

        boolean isAllowed = counter.add(byAccount, WINDOW) <= MAX_FAILURES_BY_ACCOUNT
                & counter.add(byAddress, WINDOW) <= MAX_FAILURES_BY_ADDRESS;
        if (!isAllowed) {
            counter.takeBack(byAddress);
            throw new TooManyAttemptsException(WINDOW);
        }
        try {
            T result = check.get();
            counter.reset(byAccount);
            counter.takeBack(byAddress);
            return result;
        } catch (AuthenticationException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            // Nobody got the password wrong
            counter.takeBack(byAccount);
            counter.takeBack(byAddress);
            throw exception;
        }
    }
}
