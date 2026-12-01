package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * @param sessionId identifies the browser tab
 * @param storyKey  the story open in the tab (like {@code PRU-12}), or null when none is open
 */
public record PresenceHeartbeatRequest(
        @NotNull UUID sessionId,
        @Size(max = 24) @Pattern(regexp = "[A-Za-z][A-Za-z0-9]{1,9}-\\d{1,12}") String storyKey
) {
}
