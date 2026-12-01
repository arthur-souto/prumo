package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ChangeWorkspaceAvatarCommand;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

/** Sets the workspace's picture, with the same checks as a person's. Owners and admins only. */
public interface ChangeWorkspaceAvatarUseCase {

    Workspace execute(ChangeWorkspaceAvatarCommand command);
}
