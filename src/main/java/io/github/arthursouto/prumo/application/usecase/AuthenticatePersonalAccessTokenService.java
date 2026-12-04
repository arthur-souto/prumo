package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.InvalidPersonalAccessTokenException;
import io.github.arthursouto.prumo.application.port.in.AuthenticatePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AuthenticatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.in.result.TokenCaller;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.time.Clock;
import java.time.Instant;

public class AuthenticatePersonalAccessTokenService implements AuthenticatePersonalAccessTokenUseCase {

    private final PersonalAccessTokenRepositoryPort repository;
    private final PersonalAccessTokenCodecPort codec;
    private final Clock clock;

    public AuthenticatePersonalAccessTokenService(PersonalAccessTokenRepositoryPort repository,
                                                  PersonalAccessTokenCodecPort codec,
                                                  Clock clock) {
        this.repository = repository;
        this.codec = codec;
        this.clock = clock;
    }

    @Override
    public TokenCaller execute(AuthenticatePersonalAccessTokenCommand command) {
        String raw = command.rawToken();

        if(raw == null || !raw.startsWith(PersonalAccessToken.PREFIX)) {
            throw new InvalidPersonalAccessTokenException();
        }

        Instant now = clock.instant();
        PersonalAccessToken token = repository.findByTokenHash(codec.hash(raw))
                .filter(found -> found.isActive(now))
                .orElseThrow(InvalidPersonalAccessTokenException::new);

        if(token.shouldTouch(now)) {
            repository.touch(token.getId(), now);
        }

        return new TokenCaller(token.getUserId(), token.getId(), token.getScope());
    }
}
