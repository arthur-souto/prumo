package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;
import io.github.arthursouto.prumo.domain.model.auth.TokenScope;

import java.time.Instant;
import java.util.UUID;

public record PersonalAccessTokenResponse(
        UUID id,
        String name,
        TokenScope scope,
        String hint,
        Instant createdAt,
        Instant expiresAt,
        Instant lastUsedAt,
        Instant revokedAt
) {

    public static PersonalAccessTokenResponse from(PersonalAccessToken token) {
        return new PersonalAccessTokenResponse(token.getId(), token.getName(), token.getScope(), token.getTokenHint(),
                token.getCreatedAt(), token.getExpiresAt(), token.getLastUsedAt(), token.getRevokedAt());
    }
}
