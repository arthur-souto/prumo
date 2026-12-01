package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.WorkspaceInviteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceInviteJpaRepository extends JpaRepository<WorkspaceInviteEntity, UUID> {

    Optional<WorkspaceInviteEntity> findByTokenHash(String tokenHash);

    List<WorkspaceInviteEntity> findByWorkspaceIdAndAcceptedAtIsNullAndRevokedAtIsNullOrderByCreatedAtDesc(UUID workspaceId);

    boolean existsByWorkspaceIdAndEmailAndAcceptedAtIsNullAndRevokedAtIsNull(UUID workspaceId, String email);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update WorkspaceInviteEntity i set i.acceptedAt = :acceptedAt, i.acceptedBy = :acceptedBy
            where i.id = :id and i.tokenHash = :tokenHash and i.expiresAt > :acceptedAt
              and i.acceptedAt is null and i.revokedAt is null
            """)
    int markAccepted(@Param("id") UUID id,
                     @Param("tokenHash") String tokenHash,
                     @Param("acceptedBy") UUID acceptedBy,
                     @Param("acceptedAt") Instant acceptedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WorkspaceInviteEntity i set i.revokedAt = :revokedAt where i.id = :id and i.acceptedAt is null and i.revokedAt is null")
    int markRevoked(@Param("id") UUID id, @Param("revokedAt") Instant revokedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update WorkspaceInviteEntity i set i.tokenHash = :tokenHash, i.expiresAt = :expiresAt
            where i.id = :id and i.acceptedAt is null and i.revokedAt is null
            """)
    int rotateToken(@Param("id") UUID id, @Param("tokenHash") String tokenHash, @Param("expiresAt") Instant expiresAt);
}
