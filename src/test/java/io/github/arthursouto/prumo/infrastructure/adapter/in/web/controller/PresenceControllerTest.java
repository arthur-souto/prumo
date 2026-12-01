package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.SendPresenceHeartbeatUseCase;
import io.github.arthursouto.prumo.application.port.in.command.SendPresenceHeartbeatCommand;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PresenceControllerTest {

    @Mock
    private SendPresenceHeartbeatUseCase sendHeartbeat;

    private MockMvc mockMvc;
    private final UUID userId = UUID.randomUUID();
    private final UUID workspaceId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PresenceController(sendHeartbeat))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String heartbeat() {
        return "/api/v1/workspaces/" + workspaceId + "/presence/heartbeat";
    }

    private UsernamePasswordAuthenticationToken principal() {
        return new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void aHeartbeatIsSentAsTheCallerWithTheStoryKeyUppercased() throws Exception {
        mockMvc.perform(post(heartbeat()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"" + sessionId + "\",\"storyKey\":\"pru-12\",\"userId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isNoContent());

        verify(sendHeartbeat).execute(new SendPresenceHeartbeatCommand(userId, workspaceId, sessionId, "PRU-12"));
    }

    @Test
    void theFieldBeingTypedInGoesAlongAndOnlyTitleOrDescriptionAreAccepted() throws Exception {
        mockMvc.perform(post(heartbeat()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"" + sessionId + "\",\"storyKey\":\"PRU-12\",\"editing\":\"description\"}"))
                .andExpect(status().isNoContent());

        verify(sendHeartbeat).execute(new SendPresenceHeartbeatCommand(userId, workspaceId, sessionId, "PRU-12", "description"));

        for (String bad : List.of("labels", "TITLE", "title; drop", "")) {
            mockMvc.perform(post(heartbeat()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"sessionId\":\"" + sessionId + "\",\"storyKey\":\"PRU-12\",\"editing\":\"" + bad + "\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void noStoryOpenIsNull() throws Exception {
        mockMvc.perform(post(heartbeat()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"" + sessionId + "\",\"storyKey\":null}"))
                .andExpect(status().isNoContent());

        verify(sendHeartbeat).execute(new SendPresenceHeartbeatCommand(userId, workspaceId, sessionId, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"sessionId\":\"not-a-uuid\"}",
            "{\"sessionId\":\"%s\",\"storyKey\":\"PRU\"}",
            "{\"sessionId\":\"%s\",\"storyKey\":\"1PRU-2\"}",
            "{\"sessionId\":\"%s\",\"storyKey\":\"PRU-1 OR 1=1\"}",
            "{\"sessionId\":\"%s\",\"storyKey\":\"ABCDEFGHIJK-1\"}",
            "{\"sessionId\":\"%s\",\"storyKey\":\"PRU-1234567890123\"}"
    })
    void aMalformedHeartbeatIs400AndReachesNothing(String body) throws Exception {
        mockMvc.perform(post(heartbeat()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(sessionId)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(sendHeartbeat);
    }

    @Test
    void aStrangerGets404() throws Exception {
        doThrow(new ResourceNotFoundException("Workspace not found")).when(sendHeartbeat).execute(any());

        mockMvc.perform(post(heartbeat()).principal(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"" + sessionId + "\"}"))
                .andExpect(status().isNotFound());
    }
}
