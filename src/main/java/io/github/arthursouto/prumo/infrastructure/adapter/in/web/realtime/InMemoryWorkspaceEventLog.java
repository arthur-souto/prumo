package io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime;

import io.github.arthursouto.prumo.application.port.out.WorkspaceEventPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.application.port.out.realtime.EventActor;
import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.LatePayload;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.application.port.out.realtime.WorkspaceEvent;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The live board's event log, in memory, on this instance.
 *
 * <p><b>Sequencer.</b> Each workspace has a {@link Log} whose monitor is the workspace's sequencer: assigning the next
 * version, keeping the event and queueing it on the workspace's streams all happen while holding it. Two requests
 * publishing at once are therefore serialised, and every stream gets the events in version order. Holding the lock
 * costs only serialising and queueing: the streams are written by {@link SseEmitterRegistry}'s delivery executor, so a
 * slow client never blocks a publisher (it is closed when its queue overflows).</p>
 *
 * <p>A {@link LatePayload} (a move's neighbour) is built while holding it, so what the event says is the state at the
 * moment it gets its version, whatever order the changes were saved in.</p>
 *
 * <p><b>Epoch.</b> The log is created with the application, with a random {@code epoch}. A version is only
 * comparable within the same epoch; after a restart, the clients see a new epoch and reload the board.</p>
 *
 * <p><b>Joining.</b> A stream opens on the sequencer too ({@link #join}): it is registered, gets the presence snapshot,
 * a {@code workspace.sync} and the events it missed, all before any new event can be published in the workspace. A tab
 * that comes back with another epoch, a position past the log's, a gap the buffer no longer covers or more than
 * {@code maxReplay} missing events gets {@code resync} instead, and reloads the board.</p>
 *
 * <p><b>Bounds.</b> Per workspace, at most {@code bufferSize} events and {@code maxBufferChars} characters are kept,
 * none older than {@code retention}. An event larger than {@code maxEventChars} is sent in its compact form, or as a
 * {@code board.changed} when it has none. The version counter of a workspace is never dropped, so versions never go
 * back within an epoch.</p>
 *
 * <p>It lives next to {@link SseEmitterRegistry}, in {@code adapter.in.web.realtime}, because delivering is queueing on
 * the registry's streams under the sequencer's lock, and because the {@code origin} it stamps comes from the request
 * ({@link RequestOrigin}). A single instance only: several backends would each have their own log. See
 * docs/cowork.md.</p>
 */
public class InMemoryWorkspaceEventLog implements WorkspaceEventPort {

    private final SseEmitterRegistry registry;
    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final String epoch;
    private final int bufferSize;
    private final int maxBufferChars;
    private final Duration retention;
    private final int maxEventChars;
    private final int maxReplay;
    private final Map<UUID, Log> logs = new ConcurrentHashMap<>();

    public InMemoryWorkspaceEventLog(SseEmitterRegistry registry, JsonMapper jsonMapper, Clock clock, String epoch,
                                     int bufferSize, int maxBufferChars, Duration retention, int maxEventChars, int maxReplay) {
        this.registry = registry;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.epoch = epoch;
        this.bufferSize = bufferSize;
        this.maxBufferChars = maxBufferChars;
        this.retention = retention;
        this.maxEventChars = maxEventChars;
        this.maxReplay = maxReplay;
    }

    /** One event as written on the stream: the common header, then the type's payload. */
    record EventMessage(String type, String epoch, long version, Instant at, UUID origin, EventActor actor, Object payload) {
    }

    /** An event kept for replay, already serialised. */
    record Entry(long version, Instant at, String json) {
    }

    /** A workspace's sequencer and buffer. Guarded by itself. */
    private static final class Log {

        private long version;
        private long chars;
        private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    }

    @Override
    public void publish(UUID workspaceId, List<WorkspaceEvent> events) {
        if (events.isEmpty()) {
            return;
        }
        UUID requestOrigin = RequestOrigin.current();
        Log log = logs.computeIfAbsent(workspaceId, id -> new Log());

        synchronized (log) {
            Instant at = clock.instant();
            for (WorkspaceEvent event : events) {
                // only a person's change comes back to the tab that made it; GitHub's and an agent's go to every tab
                UUID origin = event.actor().source() == ChangeSource.USER ? requestOrigin : null;
                long version = log.version + 1;
                String json = serialize(resolved(event), version, at, origin);

                log.version = version;
                log.entries.addLast(new Entry(version, at, json));
                log.chars += json.length();
                prune(log, at);
                registry.deliverSerialized(workspaceId, json);
            }
        }
    }

    @Override
    public EventPosition position(UUID workspaceId) {
        Log log = logs.get(workspaceId);
        if (log == null) {
            return new EventPosition(epoch, 0);
        }
        synchronized (log) {
            return new EventPosition(epoch, log.version);
        }
    }

    @Override
    public RealtimeStream join(UUID workspaceId, EventPosition resumeFrom, Supplier<RealtimeStream> open) {
        Log log = logs.computeIfAbsent(workspaceId, id -> new Log());

        synchronized (log) {
            RealtimeStream stream = open.get();
            prune(log, clock.instant());
            List<Entry> replay = replay(log, resumeFrom);
            boolean resync = resumeFrom != null && replay == null;
            List<Entry> sent = replay == null ? List.of() : replay;

            registry.send(stream, new RealtimeMessage(BoardPayloads.WORKSPACE_SYNC,
                    new BoardPayloads.Sync(epoch, log.version, resync, sent.size())));
            sent.forEach(entry -> registry.sendSerialized(stream, entry.json()));
            return stream;
        }
    }

    /** The events a tab at {@code from} missed; empty when it missed none; null when it cannot catch up. */
    private List<Entry> replay(Log log, EventPosition from) {
        if (from == null) {
            return List.of();
        }
        if (!epoch.equals(from.epoch()) || from.version() < 0 || from.version() > log.version) {
            return null;
        }
        long missing = log.version - from.version();
        if (missing == 0) {
            return List.of();
        }
        if (missing > maxReplay || log.entries.isEmpty() || log.entries.peekFirst().version() > from.version() + 1) {
            return null;
        }
        return log.entries.stream().filter(entry -> entry.version() > from.version()).toList();
    }

    /** Drops the events past their retention, so idle workspaces do not keep them. */
    @Scheduled(fixedDelayString = "${app.realtime.events.prune-interval:1m}", initialDelayString = "${app.realtime.events.prune-interval:1m}")
    public void prune() {
        Instant now = clock.instant();
        for (Log log : logs.values()) {
            synchronized (log) {
                prune(log, now);
            }
        }
    }

    /** Events kept for the workspace: for tests and diagnostics. */
    int buffered(UUID workspaceId) {
        Log log = logs.get(workspaceId);
        if (log == null) {
            return 0;
        }
        synchronized (log) {
            return log.entries.size();
        }
    }

    private void prune(Log log, Instant now) {
        Instant oldest = now.minus(retention);
        while (!log.entries.isEmpty() && (log.entries.size() > bufferSize || log.chars > maxBufferChars
                || log.entries.peekFirst().at().isBefore(oldest))) {
            log.chars -= log.entries.removeFirst().json().length();
        }
    }

    /** The event with its late payload (what depends on the board right now) built; this runs under the sequencer. */
    private static WorkspaceEvent resolved(WorkspaceEvent event) {
        return event.payload() instanceof LatePayload late ? new WorkspaceEvent(event.type(), event.actor(), late.resolve(), event.compact()) : event;
    }

    /** The event as is when it fits; otherwise its compact form, or a {@code board.changed} that makes clients reload. */
    private String serialize(WorkspaceEvent event, long version, Instant at, UUID origin) {
        String json = jsonMapper.writeValueAsString(new EventMessage(event.type(), epoch, version, at, origin, event.actor(), event.payload()));
        if (json.length() <= maxEventChars) {
            return json;
        }
        if (event.compact() != null) {
            String compact = jsonMapper.writeValueAsString(new EventMessage(event.type(), epoch, version, at, origin, event.actor(), event.compact()));
            if (compact.length() <= maxEventChars) {
                return compact;
            }
        }
        return jsonMapper.writeValueAsString(new EventMessage(BoardPayloads.BOARD_CHANGED, epoch, version, at, origin, event.actor(),
                new BoardPayloads.BoardChanged(BoardPayloads.TOO_LARGE)));
    }
}
