package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.GetAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetAvatarQuery;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AvatarControllerTest {

    @Mock
    private GetAvatarUseCase getAvatar;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AvatarController(getAvatar))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void thePictureIsServedWithItsTypeAndALongPrivateCache() throws Exception {
        UUID id = UUID.randomUUID();
        when(getAvatar.execute(new GetAvatarQuery(id))).thenReturn(new StoredAvatar(id, new byte[]{1, 2, 3}, "image/webp", Instant.now()));

        mockMvc.perform(get("/api/v1/avatars/" + id))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"))
                .andExpect(content().bytes(new byte[]{1, 2, 3}))
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void anUnknownPictureIs404() throws Exception {
        UUID id = UUID.randomUUID();
        when(getAvatar.execute(new GetAvatarQuery(id))).thenThrow(new ResourceNotFoundException("Avatar not found"));

        mockMvc.perform(get("/api/v1/avatars/" + id)).andExpect(status().isNotFound());
    }
}
