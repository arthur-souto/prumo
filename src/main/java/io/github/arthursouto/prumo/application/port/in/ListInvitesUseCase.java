package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ListInvitesQuery;
import io.github.arthursouto.prumo.application.port.in.result.InviteView;

import java.util.List;

/**
 * The invites of a workspace that were neither accepted nor revoked, newest first. Expired ones are included, with
 * their state, so an admin can renew them. Owners and admins only; never includes tokens.
 */
public interface ListInvitesUseCase {

    List<InviteView> execute(ListInvitesQuery query);
}
