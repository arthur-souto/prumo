package io.github.arthursouto.prumo.application.port.out.realtime;

import java.util.UUID;

/**
 * A stream just opened on a workspace's channel, before anything was sent on it.
 *
 * @param id identifies the stream to {@link io.github.arthursouto.prumo.application.port.out.RealtimeChannelPort#send}
 */
public record RealtimeStream(UUID id) {
}
