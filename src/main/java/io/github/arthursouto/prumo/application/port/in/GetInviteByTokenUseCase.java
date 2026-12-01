package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.GetInviteByTokenQuery;
import io.github.arthursouto.prumo.application.port.in.result.InvitePreview;

/**
 * What the page behind an invite link shows, before any login: workspace name, role, who invited, state and expiry.
 * Answers for any state, so the page can explain why a link no longer works. An unknown or blank token is a plain 404,
 * the same for every case, so nothing can be learned by guessing.
 */
public interface GetInviteByTokenUseCase {

    InvitePreview execute(GetInviteByTokenQuery query);
}
