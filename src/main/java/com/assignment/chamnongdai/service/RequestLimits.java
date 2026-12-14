package com.assignment.chamnongdai.service;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class RequestLimits {
    private record Counter(int attempts, long expiry) {}
    private final Map<String, Counter> counters = new HashMap<>();
    private record Failures(int count, long retryAt, long expires) {}
    private final Map<String, Failures> failures = new HashMap<>();
    private final Clock clock;
    private long nextSweep;

    public RequestLimits() { this(Clock.systemUTC()); }
    RequestLimits(Clock clock) { this.clock = clock; }

    public synchronized boolean allow(String key, int limit, long windowSeconds) {
        long now = clock.instant().getEpochSecond();
        if (now >= nextSweep) {
            counters.values().removeIf(counter -> counter.expiry() <= now);
            failures.values().removeIf(failure -> failure.expires() <= now);
            nextSweep = now + 60;
        }
        var prior = counters.get(key);
        if (prior == null || prior.expiry() <= now) {
            if (counters.size() >= 100_000 && prior == null) return false;
            counters.put(key, new Counter(1, now + windowSeconds));
            return true;
        }
        if (prior.attempts() >= limit) return false;
        counters.put(key, new Counter(prior.attempts() + 1, prior.expiry()));
        return true;
    }
    public synchronized void clear(String key) { counters.remove(key); }

    public synchronized long retryAfter(String account) {
        var entry = failures.get(account);
        return entry == null ? 0 : Math.max(0, entry.retryAt() - clock.instant().getEpochSecond());
    }

    public synchronized void loginFailed(String account) {
        long now = clock.instant().getEpochSecond();
        var previous = failures.get(account);
        if (previous == null && failures.size() >= 100_000) return;
        int count = previous == null || previous.expires() <= now ? 1 : Math.min(10, previous.count() + 1);
        long delay = count < 4 ? 0 : Math.min(300, 5L << (count - 4));
        failures.put(account, new Failures(count, now + delay, now + 900));
    }

    public synchronized void loginSucceeded(String account) {
        counters.remove("login:" + account);
        failures.remove(account);
    }
}

