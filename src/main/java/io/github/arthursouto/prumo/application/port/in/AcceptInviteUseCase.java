package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.AcceptInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.AcceptedInvite;

/**
 * The signed-in person joins the workspace with the invite's role.
 *
 * <p>Marking the invite as used and adding the member happen together, and only one of two simultaneous acceptances
 * of the same token wins. Someone who is already a member gets {@code alreadyMember = true}: their role is kept and the
 * invite is not consumed.</p>
 *
 * <p>Errors: 404 for an unknown token; otherwise an
 * {@link io.github.arthursouto.prumo.application.exceptions.InviteUnavailableException} saying whether it expired, was
 * revoked, was already used, or is meant for another e-mail.</p>
 */
public interface AcceptInviteUseCase {

    AcceptedInvite execute(AcceptInviteCommand command);
}
