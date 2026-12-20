package com.beelive.rag_eval.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Blocks a username and address pair after repeated failed logins. Counts are kept in memory, so each
 * application instance limits separately.
 */
@Service
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_TRACKED = 10_000;

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    public void requireAllowed(String username, String address) {
        Failures current = failures.get(key(username, address));
        if (current != null && current.count() >= MAX_FAILURES && !current.isExpired(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed sign-in attempts. Try again later.");
        }
    }

    public void recordFailure(String username, String address) {
        Instant now = clock.instant();
        if (failures.size() >= MAX_TRACKED) {
            failures.values().removeIf(entry -> entry.isExpired(now));
        }
        failures.compute(key(username, address), (key, current) -> current == null || current.isExpired(now)
                ? new Failures(1, now)
                : new Failures(current.count() + 1, current.startedAt()));
    }

    public void recordSuccess(String username, String address) {
        failures.remove(key(username, address));
    }

    private static String key(String username, String address) {
        return address + "|" + username;
    }

    private record Failures(int count, Instant startedAt) {
        boolean isExpired(Instant now) {
            return !now.isBefore(startedAt.plus(WINDOW));
        }
    }
}
