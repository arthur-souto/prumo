package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalAccessTokenRepositoryPort {

    PersonalAccessToken save(PersonalAccessToken token);

    Optional<PersonalAccessToken> findByTokenHash(String tokenHash);

    List<PersonalAccessToken> findAllByUserId(UUID userId);

    Optional<PersonalAccessToken> findByIdAndUserId(UUID id, UUID userId);

    long countActiveByUserId(UUID userId, Instant now);

    void touch(UUID id, Instant now);

}
