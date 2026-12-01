package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.RevokeInviteCommand;

/** Cancels an open invite, so its link stops working. Owners and admins only; 409 if it was already accepted or revoked. */
public interface RevokeInviteUseCase {

    void execute(RevokeInviteCommand command);
}
