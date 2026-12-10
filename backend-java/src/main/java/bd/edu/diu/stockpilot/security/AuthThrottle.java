package bd.edu.diu.stockpilot.security;

import bd.edu.diu.stockpilot.application.account.AccountException;
import java.time.*;
import java.util.*;

/** Bounded, process-local abuse control; distributed limiting is deferred. */
public final class AuthThrottle {
    private static final int MAX_KEYS=10000;
    private final Clock clock;
    private final Map<String,Window> windows=new HashMap<>();
    public AuthThrottle(Clock clock) { this.clock=clock; }
    public synchronized void consume(String key,int limit,Duration duration) {
        Instant now=clock.instant();
        windows.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().expiresAt));
        Window window=windows.get(key);
        if (window==null) {
            if (windows.size()>=MAX_KEYS) { reject(); }
            window=new Window(now.plus(duration));
            windows.put(key,window);
        }
        if (window.count>=limit) { reject(); }
        window.count++;
    }
    private static void reject() { throw new AccountException(AccountException.Kind.RATE_LIMITED,"Too many requests; try again later"); }
    private static final class Window {
        private final Instant expiresAt;
        private int count;
        private Window(Instant expiresAt) { this.expiresAt=expiresAt; }
    }
}

