package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RevokePersonalAccessTokenCommand;

public interface RevokePersonalAccessTokenUseCase {

    void execute(RevokePersonalAccessTokenCommand command);
}
