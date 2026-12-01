package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.SendPresenceHeartbeatCommand;

/**
 * A browser tab says it is still open in the workspace, and which story it has open (Cowork presence). Requires
 * {@code VIEW}, checked on every heartbeat: someone outside the workspace gets 404. The person is always the
 * authenticated caller, never someone the client names. The other members are told when the person comes online or
 * the stories they view change; heartbeats past the rate limit are ignored.
 */
public interface SendPresenceHeartbeatUseCase {

    void execute(SendPresenceHeartbeatCommand command);
}
