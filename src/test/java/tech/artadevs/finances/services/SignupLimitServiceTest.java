package tech.artadevs.finances.services;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import tech.artadevs.finances.exception.TooManyAttemptsException;

class SignupLimitServiceTest {
    @Test
    void stopsWhoCreatesTooManyAccountsAndNobodyElse() {
        AttemptCounter counter = mock(AttemptCounter.class);
        when(counter.add(eq("signup:1.1.1.1"), any())).thenReturn(1L, 2L, 3L);
        when(counter.add(eq("signup:2.2.2.2"), any())).thenReturn(1L);
        SignupLimitService service = new SignupLimitService(counter, 2);
        service.count("1.1.1.1");
        service.count("1.1.1.1");

        assertThrows(TooManyAttemptsException.class, () -> service.count("1.1.1.1"));
        assertDoesNotThrow(() -> service.count("2.2.2.2"));
    }
}
