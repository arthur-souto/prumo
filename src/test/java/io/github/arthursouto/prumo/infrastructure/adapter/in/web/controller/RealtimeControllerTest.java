package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.OpenRealtimeChannelUseCase;
import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.realtime.SseEmitterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RealtimeControllerTest {

    @Mock
    private OpenRealtimeChannelUseCase openChannel;

    @Mock
    private SseEmitterRegistry registry;

    private MockMvc mockMvc;
    private final UUID userId = UUID.randomUUID();
    private final UUID workspaceId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final Instant expiresAt = Instant.parse("2026-12-01T12:15:00Z");

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new RealtimeController(openChannel, registry))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String realtime() {
        return "/api/v1/workspaces/" + workspaceId + "/realtime?sessionId=" + sessionId;
    }

    private JwtAuthenticationToken token(Instant expiry) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject(userId.toString())
                .issuedAt(Instant.parse("2026-12-01T12:00:00Z")).expiresAt(expiry).build();
        return new JwtAuthenticationToken(jwt, List.of(), userId.toString());
    }

    @Test
    void connectsAsTheCallerUntilTheTokenExpires() throws Exception {
        RealtimeStream stream = new RealtimeStream(UUID.randomUUID());
        when(openChannel.execute(new OpenRealtimeChannelCommand(userId, workspaceId, sessionId, expiresAt))).thenReturn(stream);
        when(registry.emitter(stream)).thenReturn(new SseEmitter());

        mockMvc.perform(get(realtime()).principal(token(expiresAt)).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted());

        verify(openChannel).execute(new OpenRealtimeChannelCommand(userId, workspaceId, sessionId, expiresAt));
    }

    @Test
    void aStrangerGets404() throws Exception {
        when(openChannel.execute(any())).thenThrow(new ResourceNotFoundException("Workspace not found"));

        mockMvc.perform(get(realtime()).principal(token(expiresAt)).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isNotFound());
    }

    @Test
    void withoutAnExpiringTokenNoStreamIsOpened() throws Exception {
        mockMvc.perform(get(realtime()).principal(new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of()))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(openChannel, registry);
    }

    @Test
    void theTabMustBeAUuid() throws Exception {
        mockMvc.perform(get("/api/v1/workspaces/" + workspaceId + "/realtime?sessionId=tab-1").principal(token(expiresAt))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(openChannel);
    }

    @Test
    void resumesFromTheEpochAndVersionTheTabHas() throws Exception {
        UUID epoch = UUID.randomUUID();
        RealtimeStream stream = new RealtimeStream(UUID.randomUUID());
        OpenRealtimeChannelCommand command = new OpenRealtimeChannelCommand(userId, workspaceId, sessionId, expiresAt,
                new EventPosition(epoch.toString(), 42));
        when(openChannel.execute(command)).thenReturn(stream);
        when(registry.emitter(stream)).thenReturn(new SseEmitter());

        mockMvc.perform(get(realtime() + "&epoch=" + epoch.toString().toUpperCase() + "&since=42").principal(token(expiresAt))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted());

        verify(openChannel).execute(command);
    }

    @Test
    void anInvalidPositionIsRefusedWithoutEchoingIt() throws Exception {
        for (String query : List.of("&epoch=<script>&since=1", "&epoch=" + UUID.randomUUID() + "&since=-1",
                "&epoch=" + UUID.randomUUID() + "&since=1e3", "&epoch=" + UUID.randomUUID() + "&since=9999999999999999",
                "&epoch=" + UUID.randomUUID(), "&since=3")) {
            mockMvc.perform(get(realtime() + query).principal(token(expiresAt)).accept(MediaType.TEXT_EVENT_STREAM))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("script"))));
        }

        verifyNoInteractions(openChannel);
    }
}
