package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeMessage;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;

import java.time.Instant;
import java.util.UUID;

/**
 * Opens server-to-browser streams on a workspace's real-time channel. There is one room per workspace and a stream
 * belongs to exactly one room, so nothing published in a workspace reaches anyone outside it.
 *
 * <p>The adapter keeps the streams in memory, on this instance only (see docs/cowork.md), and bounds them: past the
 * limit per user or per workspace, the oldest stream is closed.</p>
 */
public interface RealtimeChannelPort {

    /**
     * Registers a new stream in the workspace's room for an already authorized member. It closes by itself at
     * {@code expiresAt}, the expiry of the token that opened it, and the browser reconnects with a fresh token. A
     * stream already open for the same {@code sessionId} (the same browser tab) is replaced.
     *
     * @param workspaceId the room
     * @param userId      the member, as authenticated; never an id sent by the client
     * @param sessionId   the browser tab, chosen by the client
     * @param expiresAt   when the stream must close
     */
    RealtimeStream open(UUID workspaceId, UUID userId, UUID sessionId, Instant expiresAt);

    /** Sends a message to one stream only: the snapshot that starts every connection. */
    void send(RealtimeStream stream, RealtimeMessage message);
}
