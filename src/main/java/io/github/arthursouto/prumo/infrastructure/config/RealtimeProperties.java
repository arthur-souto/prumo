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
 */
@ConfigurationProperties("app.realtime")
public record RealtimeProperties(Duration heartbeatInterval,
                                 Duration presenceTimeout,
                                 Duration disconnectGrace,
                                 Duration sweepInterval,
                                 int maxStreamsPerUser,
                                 int maxStreamsPerWorkspace,
                                 Duration keepAliveInterval,
                                 Sweeper sweeper) {

    public RealtimeProperties {
        heartbeatInterval = heartbeatInterval == null ? Duration.ofSeconds(10) : heartbeatInterval;
        presenceTimeout = presenceTimeout == null ? Duration.ofSeconds(30) : presenceTimeout;
        disconnectGrace = disconnectGrace == null ? Duration.ofSeconds(5) : disconnectGrace;
        sweepInterval = sweepInterval == null ? Duration.ofSeconds(5) : sweepInterval;
        maxStreamsPerUser = maxStreamsPerUser <= 0 ? 10 : maxStreamsPerUser;
        maxStreamsPerWorkspace = maxStreamsPerWorkspace <= 0 ? 500 : maxStreamsPerWorkspace;
        keepAliveInterval = keepAliveInterval == null ? Duration.ofSeconds(15) : keepAliveInterval;
        sweeper = sweeper == null ? new Sweeper(true) : sweeper;
    }

    public record Sweeper(boolean enabled) {
    }
}
