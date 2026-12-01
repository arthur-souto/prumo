package io.github.arthursouto.prumo.application.port.in.command;

import java.util.UUID;

/**
 * @param sessionId the browser tab
 * @param storyKey  the story open in the tab, already validated and uppercased, or null
 * @param editing   the field of that story the person is typing in ({@code title} or {@code description}), or null; only
 *                  counted with a story, and only for someone who may edit stories
 */
public record SendPresenceHeartbeatCommand(UUID userId, UUID workspaceId, UUID sessionId, String storyKey, String editing) {

    public SendPresenceHeartbeatCommand(UUID userId, UUID workspaceId, UUID sessionId, String storyKey) {
        this(userId, workspaceId, sessionId, storyKey, null);
    }
}
