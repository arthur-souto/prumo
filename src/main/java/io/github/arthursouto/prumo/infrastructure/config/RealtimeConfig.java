package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.application.port.in.DisconnectPresenceSessionUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DisconnectPresenceSessionCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.InMemoryWorkspaceEventLog;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.RequestOrigin;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.SseEmitterRegistry;
import io.github.arthursouto.prumo.infrastructure.adapter.out.presence.InMemoryPresenceRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
@EnableConfigurationProperties(RealtimeProperties.class)
public class RealtimeConfig {

    /** Heartbeats one tab may send per heartbeat interval: the periodic one plus opening and closing stories. */
    private static final int HEARTBEATS_PER_SESSION = 10;
    /** Heartbeats one person may send per heartbeat interval, across tabs and workspaces. */
    private static final int HEARTBEATS_PER_USER = 30;

    /** Writes the streams: a virtual thread per busy stream, so a slow client only holds up its own. */
    @Bean(destroyMethod = "close")
    ExecutorService realtimeDelivery() {
        return Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("realtime-", 0).factory());
    }

    @Bean
    SseEmitterRegistry sseEmitterRegistry(JsonMapper jsonMapper,
                                          Clock clock,
                                          RealtimeProperties properties,
                                          ExecutorService realtimeDelivery,
                                          ObjectProvider<DisconnectPresenceSessionUseCase> disconnectSession) {
        // a provider, because the use case publishes through this same registry
        return new SseEmitterRegistry(jsonMapper, clock, properties.maxStreamsPerUser(), properties.maxStreamsPerWorkspace(),
                (workspaceId, userId, sessionId) -> disconnectSession.getObject().execute(
                        new DisconnectPresenceSessionCommand(workspaceId, userId, sessionId)),
                realtimeDelivery, properties.events().maxQueuedPerStream());
    }

    /** The live board's event log; its epoch is new at every start, which makes the open boards reload. */
    @Bean
    InMemoryWorkspaceEventLog workspaceEventLog(SseEmitterRegistry registry, JsonMapper jsonMapper, Clock clock, RealtimeProperties properties) {
        RealtimeProperties.Events events = properties.events();
        return new InMemoryWorkspaceEventLog(registry, jsonMapper, clock, UUID.randomUUID().toString(), events.bufferSize(),
                events.maxBufferChars(), events.retention(), events.maxEventChars(), events.maxReplay());
    }

    /** Keeps the tab a change came from ({@code X-Prumo-Session}) on the request, for the events' {@code origin}. */
    @Bean
    RequestOrigin.Filter requestOriginFilter() {
        return new RequestOrigin.Filter();
    }

    @Bean
    InMemoryPresenceRegistry presenceRegistry(Clock clock, RealtimeProperties properties) {
        return new InMemoryPresenceRegistry(clock, properties.heartbeatInterval(), HEARTBEATS_PER_SESSION, HEARTBEATS_PER_USER);
    }
}
