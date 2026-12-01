package io.github.arthursouto.prumo.infrastructure.adapter.out.presence;

import io.github.arthursouto.prumo.application.port.out.PresenceRegistryPort;
import io.github.arthursouto.prumo.domain.model.presence.WorkspacePresence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Presence in memory, on this instance. Each workspace's presence is changed under its own lock (workspaces never
 * block each other), and dropped once nobody is online in it.
 *
 * <p>Heartbeats are counted in fixed windows of {@code window}: at most {@code maxPerSession} per tab and
 * {@code maxPerUser} per person in each window. The counters of past windows are cleaned as new ones start.</p>
 */
public class InMemoryPresenceRegistry implements PresenceRegistryPort {

    private final Map<UUID, WorkspacePresence> workspaces = new ConcurrentHashMap<>();
    private final Map<Object, Counter> counters = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration window;
    private final int maxPerSession;
    private final int maxPerUser;
    private volatile Instant lastCleanup = Instant.EPOCH;

    private record SessionKey(UUID userId, UUID sessionId) {
    }

    private record Counter(Instant windowStart, int count) {
    }

    public InMemoryPresenceRegistry(Clock clock, Duration window, int maxPerSession, int maxPerUser) {
        this.clock = clock;
        this.window = window;
        this.maxPerSession = maxPerSession;
        this.maxPerUser = maxPerUser;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T update(UUID workspaceId, Function<WorkspacePresence, T> change) {
        Object[] result = new Object[1];
        workspaces.compute(workspaceId, (id, presence) -> {
            WorkspacePresence current = presence == null ? new WorkspacePresence() : presence;
            result[0] = change.apply(current);
            return current.isEmpty() ? null : current;
        });
        return (T) result[0];
    }

    @Override
    public Set<UUID> workspaces() {
        return Set.copyOf(workspaces.keySet());
    }

    @Override
    public boolean allowHeartbeat(UUID userId, UUID sessionId) {
        Instant now = clock.instant();
        cleanup(now);
        // the person's budget is spent even by a heartbeat the tab's own limit then refuses
        boolean userAllowed = count(userId, now) <= maxPerUser;
        boolean sessionAllowed = count(new SessionKey(userId, sessionId), now) <= maxPerSession;
        return userAllowed && sessionAllowed;
    }

    /** How many tabs and people have a heartbeat counted in the current window: for tests and diagnostics. */
    public int counters() {
        return counters.size();
    }

    private int count(Object key, Instant now) {
        return counters.compute(key, (k, counter) -> counter == null || !counter.windowStart().plus(window).isAfter(now)
                ? new Counter(now, 1)
                : new Counter(counter.windowStart(), counter.count() + 1)).count();
    }

    private void cleanup(Instant now) {
        if (lastCleanup.plus(window).isAfter(now)) {
            return;
        }
        lastCleanup = now;
        counters.values().removeIf(counter -> !counter.windowStart().plus(window).isAfter(now));
    }
}
