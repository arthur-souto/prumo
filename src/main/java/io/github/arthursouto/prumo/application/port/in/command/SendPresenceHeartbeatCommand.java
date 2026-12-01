package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

/**
 * @param sessionId the browser tab
 * @param storyKey  the story open in the tab, already validated and uppercased, or null
 */
public record SendPresenceHeartbeatCommand(UUID userId, UUID workspaceId, UUID sessionId, String storyKey) {
}
