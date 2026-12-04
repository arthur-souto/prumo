package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.PersonalAccessTokenJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper.PersonalAccessTokenMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class PersonalAccessTokenPersistenceAdapter implements PersonalAccessTokenRepositoryPort {

    private final PersonalAccessTokenJpaRepository repository;

    public PersonalAccessTokenPersistenceAdapter(PersonalAccessTokenJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public PersonalAccessToken save(PersonalAccessToken token) {
        return PersonalAccessTokenMapper.toDomain(
                repository.save(PersonalAccessTokenMapper.toEntity(token))
        );
    }

    @Override
    public Optional<PersonalAccessToken> findByTokenHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash)
                .map(PersonalAccessTokenMapper::toDomain);
    }

    @Override
    public List<PersonalAccessToken> findAllByUserId(UUID userId) {
        return repository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(PersonalAccessTokenMapper::toDomain)
                .toList();
    }

    @Override
    public Optional<PersonalAccessToken> findByIdAndUserId(UUID id, UUID userId) {
        return repository.findByIdAndUserId(id, userId).map(PersonalAccessTokenMapper::toDomain);
    }

    @Override
    public long countActiveByUserId(UUID userId, Instant now) {
        return repository.countActive(userId, now);
    }

    @Override
    @Transactional
    public void touch(UUID id, Instant now) {
        repository.touch(id, now);
    }
}
