package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.DisconnectPresenceSessionCommand;

/**
 * The last real-time stream of a browser tab closed (the tab closed, lost its connection or its token expired). The
 * tab stays online for the disconnect grace, so a quick reconnect does not make the person blink, and then goes away.
 * Called by the channel adapter, not by a client request.
 */
public interface DisconnectPresenceSessionUseCase {

    void execute(DisconnectPresenceSessionCommand command);
}
