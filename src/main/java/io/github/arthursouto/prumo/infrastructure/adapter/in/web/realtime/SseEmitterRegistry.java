package io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime;

import io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort;
import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The open SSE streams of every workspace, in memory, on this instance. It implements the channel and publisher output
 * ports, and the controller takes the emitter of a stream the open-channel use case registered here.
 *
 * <p>It lives in {@code adapter.in.web.realtime}, not in {@code adapter.out}: the emitters are the responses of
 * requests this input adapter received, the controller has to reach them (FF-ADP-01 forbids {@code adapter.in}
 * depending on {@code adapter.out}), and the controller cannot depend on a use case implementation (FF-ADP-03). See
 * docs/cowork.md.</p>
 *
 * <p>Each stream times out at the expiry of the token that opened it. Past {@code maxStreamsPerUser} (across
 * workspaces) or {@code maxStreamsPerWorkspace}, the oldest stream is closed to make room. A stream that fails to
 * receive is dropped; its browser reconnects and gets a fresh snapshot.</p>
 *
 * <p>When the last stream of a browser tab closes, for whatever reason, {@link TabListener#closed} is told, so the
 * tab's presence can go away after a short grace. A stream replaced by a reconnect of the same tab does not count.</p>
 */
public class SseEmitterRegistry implements RealtimeChannelPort, RealtimePublisherPort {

    private static final Logger log = LoggerFactory.getLogger(SseEmitterRegistry.class);

    private final JsonMapper jsonMapper;
    private final Clock clock;
    private final int maxStreamsPerUser;
    private final int maxStreamsPerWorkspace;
    private final TabListener tabListener;
    /** Oldest first. Guarded by {@code this}; emitters are always called outside the lock. */
    private final Map<UUID, Stream> streams = new LinkedHashMap<>();

    public SseEmitterRegistry(JsonMapper jsonMapper, Clock clock, int maxStreamsPerUser, int maxStreamsPerWorkspace,
                              TabListener tabListener) {
        this.jsonMapper = jsonMapper;
        this.clock = clock;
        this.maxStreamsPerUser = maxStreamsPerUser;
        this.maxStreamsPerWorkspace = maxStreamsPerWorkspace;
        this.tabListener = tabListener;
    }

    /** Told when a browser tab has no stream left in a workspace. */
    @FunctionalInterface
    public interface TabListener {

        void closed(UUID workspaceId, UUID userId, UUID sessionId);
    }

    private record Stream(UUID id, UUID workspaceId, UUID userId, UUID sessionId, SseEmitter emitter) {
    }

    @Override
    public RealtimeStream open(UUID workspaceId, UUID userId, UUID sessionId, Instant expiresAt) {
        long timeout = Math.max(1, Duration.between(clock.instant(), expiresAt).toMillis());
        Stream stream = new Stream(UUID.randomUUID(), workspaceId, userId, sessionId, new SseEmitter(timeout));
        stream.emitter().onTimeout(stream.emitter()::complete);
        stream.emitter().onCompletion(() -> ended(stream));
        stream.emitter().onError(error -> ended(stream));

        List<Stream> replaced = new ArrayList<>();
        synchronized (this) {
            replaced.addAll(removeWhere(other -> other.userId().equals(userId) && other.sessionId().equals(sessionId)
                    && other.workspaceId().equals(workspaceId)));
            replaced.addAll(removeOldest(other -> other.userId().equals(userId), maxStreamsPerUser - 1));
            replaced.addAll(removeOldest(other -> other.workspaceId().equals(workspaceId), maxStreamsPerWorkspace - 1));
            streams.put(stream.id(), stream);
        }

        replaced.forEach(SseEmitterRegistry::complete);
        log.debug("Realtime stream {} opened in workspace {} ({} replaced)", stream.id(), workspaceId, replaced.size());
        return new RealtimeStream(stream.id());
    }

    /** The emitter the controller returns for a stream just opened; an already closed one if it was replaced meanwhile. */
    public SseEmitter emitter(RealtimeStream stream) {
        Stream found;
        synchronized (this) {
            found = streams.get(stream.id());
        }
        if (found != null) {
            return found.emitter();
        }
        SseEmitter closed = new SseEmitter();
        closed.complete();
        return closed;
    }

    @Override
    public void send(RealtimeStream stream, RealtimeMessage message) {
        deliver(select(other -> other.id().equals(stream.id())), message);
    }

    @Override
    public void broadcast(UUID workspaceId, RealtimeMessage message) {
        deliver(select(stream -> stream.workspaceId().equals(workspaceId)), message);
    }

    @Override
    public void broadcastExcept(UUID workspaceId, UUID userId, RealtimeMessage message) {
        deliver(select(stream -> stream.workspaceId().equals(workspaceId) && !stream.userId().equals(userId)), message);
    }

    @Override
    public void sendTo(UUID workspaceId, UUID userId, RealtimeMessage message) {
        deliver(select(stream -> stream.workspaceId().equals(workspaceId) && stream.userId().equals(userId)), message);
    }

    @Override
    public void close(UUID workspaceId, UUID userId) {
        List<Stream> closed;
        synchronized (this) {
            closed = removeWhere(stream -> stream.workspaceId().equals(workspaceId) && stream.userId().equals(userId));
        }
        closed.forEach(SseEmitterRegistry::complete);
        log.debug("Closed {} realtime stream(s) of a member of workspace {}", closed.size(), workspaceId);
    }

    /** A comment on every stream, so proxies and load balancers do not cut an idle connection. */
    @Scheduled(fixedDelayString = "${app.realtime.keep-alive-interval:15s}", initialDelayString = "${app.realtime.keep-alive-interval:15s}")
    public void keepAlive() {
        for (Stream stream : select(stream -> true)) {
            try {
                stream.emitter().send(SseEmitter.event().comment("keep-alive"));
            } catch (IOException | IllegalStateException exception) {
                fail(stream, exception);
            }
        }
    }

    /** How many streams are open: for tests and diagnostics. */
    public synchronized int size() {
        return streams.size();
    }

    /** Whether the stream is still open here. */
    public synchronized boolean isOpen(RealtimeStream stream) {
        return streams.containsKey(stream.id());
    }

    private void deliver(List<Stream> targets, RealtimeMessage message) {
        if (targets.isEmpty()) {
            return;
        }
        String json = jsonMapper.writeValueAsString(message);
        for (Stream stream : targets) {
            try {
                stream.emitter().send(SseEmitter.event().data(json, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException exception) {
                fail(stream, exception);
            }
        }
    }

    private void fail(Stream stream, Exception exception) {
        log.debug("Realtime stream {} dropped: {}", stream.id(), exception.getMessage());
        drop(stream);
        complete(stream);
    }

    private synchronized List<Stream> select(Predicate<Stream> filter) {
        return streams.values().stream().filter(filter).toList();
    }

    private synchronized void drop(Stream stream) {
        streams.remove(stream.id(), stream);
    }

    /** The response of the stream is over: forget it and, if it was the tab's last one, tell the listener. */
    private void ended(Stream stream) {
        boolean lastOfTab;
        synchronized (this) {
            streams.remove(stream.id(), stream);
            lastOfTab = streams.values().stream().noneMatch(other -> other.workspaceId().equals(stream.workspaceId())
                    && other.userId().equals(stream.userId()) && other.sessionId().equals(stream.sessionId()));
        }
        if (lastOfTab) {
            try {
                tabListener.closed(stream.workspaceId(), stream.userId(), stream.sessionId());
            } catch (RuntimeException exception) {
                log.debug("Could not mark the tab of stream {} as disconnected: {}", stream.id(), exception.getMessage());
            }
        }
    }

    private List<Stream> removeWhere(Predicate<Stream> filter) {
        List<Stream> removed = streams.values().stream().filter(filter).toList();
        removed.forEach(stream -> streams.remove(stream.id()));
        return removed;
    }

    /** Removes the oldest matching streams until at most {@code keep} remain. */
    private List<Stream> removeOldest(Predicate<Stream> filter, int keep) {
        List<Stream> matching = streams.values().stream().filter(filter).toList();
        List<Stream> removed = matching.subList(0, Math.max(0, matching.size() - keep));
        removed.forEach(stream -> streams.remove(stream.id()));
        return removed;
    }

    private static void complete(Stream stream) {
        try {
            stream.emitter().complete();
        } catch (IllegalStateException alreadyDone) {
            // completed by the container or by a previous failure
        }
    }
}
