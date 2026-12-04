package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.CreatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.in.result.CreatedPersonalAccessToken;

public interface CreatePersonalAccessTokenUseCase {

    CreatedPersonalAccessToken execute(CreatePersonalAccessTokenCommand command);
}
