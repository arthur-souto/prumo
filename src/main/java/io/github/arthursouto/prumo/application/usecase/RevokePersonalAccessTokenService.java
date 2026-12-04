package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RevokePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RevokePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.time.Clock;

public class RevokePersonalAccessTokenService implements RevokePersonalAccessTokenUseCase {

    private final PersonalAccessTokenRepositoryPort repositoryPort;
    private final Clock clock;

    public RevokePersonalAccessTokenService(PersonalAccessTokenRepositoryPort repositoryPort, Clock clock) {
        this.repositoryPort = repositoryPort;
        this.clock = clock;
    }

    @Override
    public void execute(RevokePersonalAccessTokenCommand command) {
        PersonalAccessToken token = repositoryPort.findByIdAndUserId(command.tokenId(), command.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Token not found for the given user"));
        token.revoke(clock.instant());
        repositoryPort.save(token);
    }
}
