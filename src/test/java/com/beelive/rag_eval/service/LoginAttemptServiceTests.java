package com.beelive.rag_eval.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginAttemptServiceTests {

    private final Clock clock = mock(Clock.class);
    private final Instant start = Instant.parse("2026-01-01T00:00:00Z").atOffset(ZoneOffset.UTC).toInstant();
    private final LoginAttemptService attempts = new LoginAttemptService(clock);

    @Test
    void blocksRepeatedFailuresUntilTheWindowEnds() {
        when(clock.instant()).thenReturn(start);
        for (int failure = 0; failure < LoginAttemptService.MAX_FAILURES; failure++) {
            assertDoesNotThrow(() -> attempts.requireAllowed("admin", "1.1.1.1"));
            attempts.recordFailure("admin", "1.1.1.1");
        }

        assertEquals(429, assertThrows(ResponseStatusException.class,
                () -> attempts.requireAllowed("admin", "1.1.1.1")).getStatusCode().value());
        assertDoesNotThrow(() -> attempts.requireAllowed("admin", "2.2.2.2"));

        when(clock.instant()).thenReturn(start.plus(LoginAttemptService.WINDOW));
        assertDoesNotThrow(() -> attempts.requireAllowed("admin", "1.1.1.1"));
    }

    @Test
    void successClearsEarlierFailures() {
        when(clock.instant()).thenReturn(start);
        for (int failure = 0; failure < LoginAttemptService.MAX_FAILURES - 1; failure++) {
            attempts.recordFailure("admin", "1.1.1.1");
        }
        attempts.recordSuccess("admin", "1.1.1.1");
        attempts.recordFailure("admin", "1.1.1.1");

        assertDoesNotThrow(() -> attempts.requireAllowed("admin", "1.1.1.1"));
    }
}
