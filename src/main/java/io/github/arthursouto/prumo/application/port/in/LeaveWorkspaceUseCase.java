package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;

/**
 * The person who asks leaves the workspace. Any member or admin can; the owner cannot (409), because ownership cannot be
 * transferred yet, and neither can the last owner or admin (409). Someone outside the workspace gets 404.
 */
public interface LeaveWorkspaceUseCase {

    void execute(LeaveWorkspaceCommand command);
}
