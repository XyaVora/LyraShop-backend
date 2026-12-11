package com.lyrashop.support;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Per-process limits. Only socket peer addresses are trusted, never client-supplied forwarding headers. */
@Component
public class SupportChatGuard {
    private final Map<String, Window> windows = new HashMap<>();
    private final Semaphore concurrent = new Semaphore(3);
    private final Clock clock;
    private long globalMinute = -1;
    private int globalCount;

    public SupportChatGuard() { this(Clock.systemUTC()); }
    SupportChatGuard(Clock clock) { this.clock = clock; }

    public synchronized void acquire(String peer, String userId) {
        long minute = clock.millis() / 60000;
        windows.entrySet().removeIf(entry -> entry.getValue().minute() != minute);
        if (minute != globalMinute) { globalMinute = minute; globalCount = 0; }
        String identity = userId == null ? "ip:" + peer : "user:" + userId;
        Window previous = windows.get(identity);
        int count = previous == null ? 0 : previous.count();
        if (count >= 10 || globalCount >= 60 || windows.size() >= 2000 || !concurrent.tryAcquire()) {
            throw new SupportChatException(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMITED",
                    "Có nhiều yêu cầu tư vấn. Bạn vui lòng thử lại sau một phút.");
        }
        windows.put(identity, new Window(minute, count + 1));
        globalCount++;
    }

    public void release() { concurrent.release(); }
    private record Window(long minute, int count) {}
}
