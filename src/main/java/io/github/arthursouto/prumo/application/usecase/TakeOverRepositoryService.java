package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.TakeOverRepositoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.TakeOverRepositoryCommand;
import io.github.arthursouto.prumo.application.port.out.ConnectedRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.GithubPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.github.ConnectedRepository;

/**
 * Checks with GitHub that the caller's own token reaches the repository before handing it over, so a repository never
 * ends up tied to a token that cannot sync it.
 */
public class TakeOverRepositoryService implements TakeOverRepositoryUseCase {

    private final WorkspaceAccess access;
    private final GithubTokens tokens;
    private final GithubPort github;
    private final ConnectedRepositoryPort repositoryPort;

    public TakeOverRepositoryService(WorkspaceAccess access,
                                     GithubTokens tokens,
                                     GithubPort github,
                                     ConnectedRepositoryPort repositoryPort) {
        this.access = access;
        this.tokens = tokens;
        this.github = github;
        this.repositoryPort = repositoryPort;
    }

    @Override
    public ConnectedRepository execute(TakeOverRepositoryCommand command) {
        access.editor(command.userId(), command.workspaceId());

        ConnectedRepository repository = repositoryPort.findById(command.repositoryId())
                .filter(found -> found.getWorkspaceId().equals(command.workspaceId()))
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found"));

        github.getRepository(tokens.of(command.userId()), repository.getOwner(), repository.getName());
        repository.handOver(command.userId());

        return repositoryPort.save(repository);
    }
}
