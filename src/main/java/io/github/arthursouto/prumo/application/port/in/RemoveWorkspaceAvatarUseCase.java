package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceAvatarCommand;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

/** Goes back to the workspace's initial. Owners and admins only. */
public interface RemoveWorkspaceAvatarUseCase {

    Workspace execute(RemoveWorkspaceAvatarCommand command);
}
