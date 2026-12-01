package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;

/**
 * Removes someone from a workspace. Owners and admins remove members and other admins; nobody removes the owner (403),
 * and a member gets 403. A requester outside the workspace, or a target who is not a member, gets 404. The workspace
 * always keeps an owner or admin (409). Passing one's own id is the same as leaving ({@link LeaveWorkspaceUseCase}).
 */
public interface RemoveWorkspaceMemberUseCase {

    void execute(RemoveWorkspaceMemberCommand command);
}
