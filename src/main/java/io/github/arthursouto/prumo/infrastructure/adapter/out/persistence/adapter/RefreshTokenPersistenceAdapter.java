package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.RefreshTokenRepositoryPort;
import io.github.arthursouto.prumo.domain.model.auth.RefreshToken;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.RefreshTokenJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper.RefreshTokenMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class RefreshTokenPersistenceAdapter implements RefreshTokenRepositoryPort {

    private final RefreshTokenJpaRepository repository;

    public RefreshTokenPersistenceAdapter(RefreshTokenJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public RefreshToken save(RefreshToken refreshToken) {
        return RefreshTokenMapper.toDomain(repository.save(RefreshTokenMapper.toEntity(refreshToken)));
    }

    @Override
    public Optional<RefreshToken> findByTokenHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(RefreshTokenMapper::toDomain);
    }

    @Override
    @Transactional
    public boolean rotate(RefreshToken current, RefreshToken next) {
        if (repository.revokeIfActive(current.getId(), current.getRevokedAt()) == 0) {
            return false;
        }

        repository.save(RefreshTokenMapper.toEntity(next));
        return true;
    }

    @Override
    @Transactional
    public void revokeFamily(UUID familyId, Instant revokedAt) {
        repository.revokeFamily(familyId, revokedAt);
    }

    @Override
    @Transactional
    public void revokeAllOfUser(UUID userId, Instant revokedAt) {
        repository.revokeAllOfUser(userId, revokedAt);
    }
}
