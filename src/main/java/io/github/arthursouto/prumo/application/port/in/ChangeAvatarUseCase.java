package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ChangeAvatarCommand;
import io.github.arthursouto.prumo.domain.model.user.User;

/**
 * Sets the signed-in person's picture. PNG, JPEG or WebP, checked by the content; too large or another type is rejected
 * with {@link io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException}. The previous uploaded picture is deleted.
 */
public interface ChangeAvatarUseCase {

    User execute(ChangeAvatarCommand command);
}
