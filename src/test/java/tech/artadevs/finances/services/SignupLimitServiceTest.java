package tech.artadevs.finances.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import tech.artadevs.finances.exception.TooManyAttemptsException;

class SignupLimitServiceTest {
    @Test
    void stopsWhoCreatesTooManyAccountsAndNobodyElse() {
        SignupLimitService service = new SignupLimitService(2);
        service.count("1.1.1.1");
        service.count("1.1.1.1");

        assertThrows(TooManyAttemptsException.class, () -> service.count("1.1.1.1"));
        assertDoesNotThrow(() -> service.count("2.2.2.2"));
    }
}
