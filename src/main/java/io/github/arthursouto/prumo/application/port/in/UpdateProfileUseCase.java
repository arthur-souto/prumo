package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.UpdateProfileCommand;
import io.github.arthursouto.prumo.domain.model.user.User;

/** Changes the name the signed-in person shows to others. The e-mail is not editable: it identifies the account. */
public interface UpdateProfileUseCase {

    User execute(UpdateProfileCommand command);
}
