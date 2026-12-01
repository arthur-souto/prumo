package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.TakeOverRepositoryCommand;
import io.github.arthursouto.prumo.domain.model.github.ConnectedRepository;

/**
 * An owner or admin makes a connected repository sync with their own GitHub token, keeping the repository, its pull
 * requests and the stories linked to it. Meant for when whoever connected it left the workspace or lost access, so that
 * nobody has to disconnect (which deletes the pull request links) and connect again.
 */
public interface TakeOverRepositoryUseCase {

    /**
     * @throws io.github.arthursouto.prumo.domain.exceptions.ForbiddenException for a {@code MEMBER}
     * @throws io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException outside the workspace, or for a
     *         repository of another workspace
     * @throws io.github.arthursouto.prumo.application.exceptions.GithubIntegrationException when the caller has no token
     *         or their token cannot reach the repository; nothing changes then
     */
    ConnectedRepository execute(TakeOverRepositoryCommand command);
}
