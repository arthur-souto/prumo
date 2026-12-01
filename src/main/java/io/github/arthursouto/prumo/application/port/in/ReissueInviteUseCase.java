package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ReissueInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;

/**
 * "Resend": gives an open invite a new token and a full validity again, expired or not. The previous link stops working
 * at once. Like {@link CreateInviteUseCase}, the result is the only place the new plain token exists. Owners and admins
 * only; 409 if the invite was already accepted or revoked.
 */
public interface ReissueInviteUseCase {

    IssuedInvite execute(ReissueInviteCommand command);
}
