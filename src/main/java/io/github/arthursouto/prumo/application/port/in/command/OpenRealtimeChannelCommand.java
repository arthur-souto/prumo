package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;

import java.time.Instant;
import java.util.UUID;

/**
 * @param expiresAt  when the token used to connect expires, taken from the authenticated principal
 * @param resumeFrom where the tab's board stands (epoch and last version applied), to replay what it missed; null for
 *                   a tab with no board position
 */
public record OpenRealtimeChannelCommand(UUID userId, UUID workspaceId, UUID sessionId, Instant expiresAt, EventPosition resumeFrom) {

    public OpenRealtimeChannelCommand(UUID userId, UUID workspaceId, UUID sessionId, Instant expiresAt) {
        this(userId, workspaceId, sessionId, expiresAt, null);
    }
}
