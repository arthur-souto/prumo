package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RemoveAvatarCommand;
import io.github.arthursouto.prumo.domain.model.user.User;

/** Goes back to the initials. Removing when there is no picture is not an error. */
public interface RemoveAvatarUseCase {

    User execute(RemoveAvatarCommand command);
}
