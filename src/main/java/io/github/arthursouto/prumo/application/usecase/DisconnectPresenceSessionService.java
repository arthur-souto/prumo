package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DisconnectPresenceSessionUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DisconnectPresenceSessionCommand;

public class DisconnectPresenceSessionService implements DisconnectPresenceSessionUseCase {

    private final Presences presences;

    public DisconnectPresenceSessionService(Presences presences) {
        this.presences = presences;
    }

    @Override
    public void execute(DisconnectPresenceSessionCommand command) {
        presences.disconnected(command.workspaceId(), command.userId(), command.sessionId());
    }
}
