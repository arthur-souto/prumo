package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.OpenRealtimeChannelCommand;
import io.github.arthursouto.prumo.application.port.out.realtime.RealtimeStream;

/**
 * Connects a member to the real-time channel of a workspace (Cowork). Requires {@code VIEW}: someone outside the
 * workspace gets 404 and no stream is opened. The stream receives a {@code presence.snapshot} first, on every connect
 * and reconnect, then the workspace's messages as they happen; there is no replay of what was missed while offline.
 * It closes when the token that opened it expires, or right away when the member leaves or is removed.
 */
public interface OpenRealtimeChannelUseCase {

    RealtimeStream execute(OpenRealtimeChannelCommand command);
}
