package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.application.port.in.DisconnectPresenceSessionUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DisconnectPresenceSessionCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.SseEmitterRegistry;
import io.github.arthursouto.prumo.infrastructure.adapter.out.presence.InMemoryPresenceRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(RealtimeProperties.class)
public class RealtimeConfig {

    /** Heartbeats one tab may send per heartbeat interval: the periodic one plus opening and closing stories. */
    private static final int HEARTBEATS_PER_SESSION = 10;
    /** Heartbeats one person may send per heartbeat interval, across tabs and workspaces. */
    private static final int HEARTBEATS_PER_USER = 30;

    @Bean
    SseEmitterRegistry sseEmitterRegistry(JsonMapper jsonMapper,
                                          Clock clock,
                                          RealtimeProperties properties,
                                          ObjectProvider<DisconnectPresenceSessionUseCase> disconnectSession) {
        // a provider, because the use case publishes through this same registry
        return new SseEmitterRegistry(jsonMapper, clock, properties.maxStreamsPerUser(), properties.maxStreamsPerWorkspace(),
                (workspaceId, userId, sessionId) -> disconnectSession.getObject().execute(
                        new DisconnectPresenceSessionCommand(workspaceId, userId, sessionId)));
    }

    @Bean
    InMemoryPresenceRegistry presenceRegistry(Clock clock, RealtimeProperties properties) {
        return new InMemoryPresenceRegistry(clock, properties.heartbeatInterval(), HEARTBEATS_PER_SESSION, HEARTBEATS_PER_USER);
    }
}
