package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.PersonalAccessTokenEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PersonalAccessTokenJpaRepository extends JpaRepository<PersonalAccessTokenEntity, UUID> {

    Optional<PersonalAccessTokenEntity> findByTokenHash(String tokenHash);

    List<PersonalAccessTokenEntity> findAllByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<PersonalAccessTokenEntity> findByIdAndUserId(UUID id, UUID userId);

    @Query("""
            select count(t) from PersonalAccessTokenEntity t
            where t.userId = :userId and t.revokedAt is null and (t.expiresAt is null or t.expiresAt > :now)
            """)
    long countActive(@Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("update PersonalAccessTokenEntity t set t.lastUsedAt = :at where t.id = :id")
    int touch(@Param("id") UUID id, @Param("at") Instant at);
}
