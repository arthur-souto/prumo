package io.github.arthursouto.prumo.infrastructure.config;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.SseEmitterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(RealtimeProperties.class)
public class RealtimeConfig {

    @Bean
    SseEmitterRegistry sseEmitterRegistry(JsonMapper jsonMapper, Clock clock, RealtimeProperties properties) {
        return new SseEmitterRegistry(jsonMapper, clock, properties.maxStreamsPerUser(), properties.maxStreamsPerWorkspace());
    }
}
