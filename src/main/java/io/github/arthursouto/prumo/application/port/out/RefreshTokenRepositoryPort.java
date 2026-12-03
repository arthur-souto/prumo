package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.auth.RefreshToken;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepositoryPort {

    RefreshToken save(RefreshToken refreshToken);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Revokes {@code current} and saves {@code next}, in one transaction, only if {@code current} is still active.
     *
     * @return false, saving nothing, when another request revoked it first
     */
    boolean rotate(RefreshToken current, RefreshToken next);

    void revokeFamily(UUID familyId, Instant revokedAt);

    /** Ends every session of the user, as after a password change. */
    void revokeAllOfUser(UUID userId, Instant revokedAt);
}
