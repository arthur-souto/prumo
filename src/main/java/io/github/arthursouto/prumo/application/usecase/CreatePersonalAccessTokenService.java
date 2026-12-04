package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.CreatePersonalAccessTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.CreatePersonalAccessTokenCommand;
import io.github.arthursouto.prumo.application.port.in.result.CreatedPersonalAccessToken;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class CreatePersonalAccessTokenService implements CreatePersonalAccessTokenUseCase {

    private static final int MAX_DAYS = 365;

    private final PersonalAccessTokenRepositoryPort repository;
    private final PersonalAccessTokenCodecPort codec;
    private final Clock clock;

    public CreatePersonalAccessTokenService(PersonalAccessTokenRepositoryPort repository, PersonalAccessTokenCodecPort codec, Clock clock) {
        this.repository = repository;
        this.codec = codec;
        this.clock = clock;
    }

    @Override
    public CreatedPersonalAccessToken execute(CreatePersonalAccessTokenCommand command) {
        Instant now = clock.instant();
        Integer days = command.expiresInDays();

        if(days != null && (days < 1 || days > MAX_DAYS)) {
            throw new BusinessRuleException("A token lasts from 1 to " + MAX_DAYS + " days, or never expires");
        }

        if (repository.countActiveByUserId(command.userId(), now) >= PersonalAccessToken.MAX_ACTIVE_PER_USER) {
            throw new BusinessRuleException("You can have at most " + PersonalAccessToken.MAX_ACTIVE_PER_USER
                    + " active tokens; revoke one to create another");
        }

        String raw = codec.generate();
        Instant expiresAt = days == null ? null : now.plus(Duration.ofDays(days));

        PersonalAccessToken token = PersonalAccessToken.issue(
                command.userId(),
                command.name(),
                raw,
                codec.hash(raw),
                command.scope(),
                now,
                expiresAt
        );

        return new CreatedPersonalAccessToken(
                repository.save(token),
                raw
        );
    }
}
