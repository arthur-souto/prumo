package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;

import java.util.UUID;

/**
 * Publishes messages to the streams open on a workspace's real-time channel. Delivery is best effort: a stream that
 * fails to receive is closed, and the browser reconnects and gets a fresh snapshot. Nothing is stored or replayed.
 */
public interface RealtimePublisherPort {

    /** To every stream in the workspace. */
    void broadcast(UUID workspaceId, RealtimeMessage message);

    /** To every stream in the workspace except those of {@code userId}: the person who caused the change. */
    void broadcastExcept(UUID workspaceId, UUID userId, RealtimeMessage message);

    /** To every stream {@code userId} has open in the workspace (all their tabs). */
    void sendTo(UUID workspaceId, UUID userId, RealtimeMessage message);

    /** Closes every stream {@code userId} has open in the workspace, right away: they left or were removed. */
    void close(UUID workspaceId, UUID userId);
}
