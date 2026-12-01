package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.CreateInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;

/**
 * An owner or admin invites someone to the workspace as ADMIN, MEMBER or VIEWER.
 *
 * <p>The result carries the plain token of the link. It is returned this one time and never stored: the database only
 * keeps its hash, so the link cannot be shown again later (only replaced, see {@link ReissueInviteUseCase}).</p>
 *
 * <p>The e-mail is optional. When given, it is normalized (trimmed, lower case) and only the account with that e-mail
 * can accept. Errors: 403 for a MEMBER, 404 for someone outside the workspace, 409 when that e-mail already belongs to a
 * member or already has an open invite here, 422 for the OWNER role.</p>
 */
public interface CreateInviteUseCase {

    IssuedInvite execute(CreateInviteCommand command);
}
