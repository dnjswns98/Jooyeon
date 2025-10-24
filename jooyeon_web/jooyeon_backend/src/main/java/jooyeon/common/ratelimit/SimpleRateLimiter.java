package jooyeon.common.ratelimit;

import org.springframework.stereotype.Component;

@Component
public class SimpleRateLimiter {
    private final long minIntervalMs = 120;
    private volatile long last;

    public synchronized void acquire() {
        long now = System.currentTimeMillis();
        long wait = (last + minIntervalMs) - now;
        if (wait > 0) {
            try { Thread.sleep(wait); } catch (InterruptedException ignored) {}
        }
        last = System.currentTimeMillis();
    }
}
