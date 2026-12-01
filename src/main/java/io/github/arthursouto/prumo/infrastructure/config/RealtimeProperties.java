package io.github.arthursouto.prumo.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Timings and limits of Cowork's real-time channel ({@code app.realtime}). See docs/cowork.md.
 *
 * @param heartbeatInterval      how often an open tab tells the server it is still there
 * @param presenceTimeout        how long without a heartbeat before someone is considered gone
 * @param disconnectGrace        how long a tab whose stream closed stays present, so a reconnect does not blink
 * @param sweepInterval          how often expired presence is removed
 * @param maxStreamsPerUser      open streams one person may hold, across workspaces; past it the oldest is closed
 * @param maxStreamsPerWorkspace open streams one workspace may hold; past it the oldest is closed
 * @param keepAliveInterval      how often an idle stream gets a comment, so proxies do not cut it
 * @param sweeper                the scheduled removal of expired presence
 * @param events                 the live board's event log
 */
@ConfigurationProperties("app.realtime")
public record RealtimeProperties(Duration heartbeatInterval,
                                 Duration presenceTimeout,
                                 Duration disconnectGrace,
                                 Duration sweepInterval,
                                 int maxStreamsPerUser,
                                 int maxStreamsPerWorkspace,
                                 Duration keepAliveInterval,
                                 Sweeper sweeper,
                                 Events events) {

    public RealtimeProperties {
        heartbeatInterval = heartbeatInterval == null ? Duration.ofSeconds(10) : heartbeatInterval;
        presenceTimeout = presenceTimeout == null ? Duration.ofSeconds(30) : presenceTimeout;
        disconnectGrace = disconnectGrace == null ? Duration.ofSeconds(5) : disconnectGrace;
        sweepInterval = sweepInterval == null ? Duration.ofSeconds(5) : sweepInterval;
        maxStreamsPerUser = maxStreamsPerUser <= 0 ? 10 : maxStreamsPerUser;
        maxStreamsPerWorkspace = maxStreamsPerWorkspace <= 0 ? 500 : maxStreamsPerWorkspace;
        keepAliveInterval = keepAliveInterval == null ? Duration.ofSeconds(15) : keepAliveInterval;
        sweeper = sweeper == null ? new Sweeper(true) : sweeper;
        events = events == null ? new Events(0, 0, null, 0, 0, 0, null) : events;
    }

    public record Sweeper(boolean enabled) {
    }

    /**
     * Bounds of the live board's in-memory event log ({@code app.realtime.events}).
     *
     * @param bufferSize         events kept per workspace for replay
     * @param maxBufferChars     characters kept per workspace for replay, whichever limit comes first
     * @param retention          how long an event is kept for replay
     * @param maxReplay          most events replayed to a reconnecting tab; past it, the tab reloads the board
     * @param maxEventChars      largest event sent as is; a larger one goes compact or as {@code board.changed}
     * @param maxQueuedPerStream messages a stream may have waiting to be written; past it, the stream is closed
     * @param pruneInterval      how often expired events are dropped
     */
    public record Events(int bufferSize,
                         int maxBufferChars,
                         Duration retention,
                         int maxReplay,
                         int maxEventChars,
                         int maxQueuedPerStream,
                         Duration pruneInterval) {

        public Events {
            bufferSize = bufferSize <= 0 ? 1000 : bufferSize;
            maxBufferChars = maxBufferChars <= 0 ? 1_000_000 : maxBufferChars;
            retention = retention == null ? Duration.ofMinutes(10) : retention;
            maxReplay = maxReplay <= 0 ? 200 : maxReplay;
            maxEventChars = maxEventChars <= 0 ? 32_768 : maxEventChars;
            maxQueuedPerStream = maxQueuedPerStream <= 0 ? 500 : maxQueuedPerStream;
            pruneInterval = pruneInterval == null ? Duration.ofMinutes(1) : pruneInterval;
        }
    }
}
