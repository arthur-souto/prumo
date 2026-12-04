package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.AuthenticatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.in.result.TokenCaller;

public interface AuthenticatePersonalAccessTokenUseCase {

    TokenCaller execute(AuthenticatePersonalAccessTokenCommand command);
}
