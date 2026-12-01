package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ChangeMemberRoleCommand;
import io.github.arthursouto.prumo.application.port.in.result.MemberView;

/**
 * An owner or admin gives a member another role ({@code ADMIN}, {@code MEMBER} or {@code VIEWER}). The new role holds
 * from the member's next request.
 * <ul>
 *     <li>without {@code MANAGE_MEMBERS}: 403 {@code PERMISSION_DENIED}; outside the workspace: 404;</li>
 *     <li>a target who is not a member: 404;</li>
 *     <li>the owner's role: 403 {@code OWNER_PROTECTED}; making anyone {@code OWNER}: 422;</li>
 *     <li>leaving the workspace without an owner or admin: 409 {@code LAST_ADMIN};</li>
 *     <li>the role the member already has: nothing changes and nothing is recorded.</li>
 * </ul>
 */
public interface ChangeMemberRoleUseCase {

    MemberView execute(ChangeMemberRoleCommand command);
}
