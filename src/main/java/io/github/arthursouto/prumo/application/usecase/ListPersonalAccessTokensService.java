package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ListPersonalAccessTokensUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ListPersonalAccessTokensQuery;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.util.List;

public class ListPersonalAccessTokensService implements ListPersonalAccessTokensUseCase {

    private final PersonalAccessTokenRepositoryPort repositoryPort;

    public ListPersonalAccessTokensService(PersonalAccessTokenRepositoryPort repositoryPort) {
        this.repositoryPort = repositoryPort;
    }

    @Override
    public List<PersonalAccessToken> execute(ListPersonalAccessTokensQuery query) {
        return repositoryPort.findAllByUserId(query.userId());
    }
}
