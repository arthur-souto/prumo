package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ListPersonalAccessTokensQuery;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.util.List;

public interface ListPersonalAccessTokensUseCase {

    List<PersonalAccessToken> execute(ListPersonalAccessTokensQuery query);
}
