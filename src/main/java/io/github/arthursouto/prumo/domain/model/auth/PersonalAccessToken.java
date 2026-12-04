package io.github.arthursouto.prumo.domain.model.auth;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public class PersonalAccessToken {

    public static final String PREFIX = "prumo_pat_";
    public static final int MAX_ACTIVE_PER_USER = 20;
    public static final int MAX_NAME_LENGTH = 80;
    private static final int HINT_LENGTH = 4;
    private static final Duration TOUCH_INTERVAL = Duration.ofMinutes(1);

    private final UUID id;
    private final UUID userId;
    private final String name;
    private final String tokenHash;
    private final String tokenHint;
    private final TokenScope scope;
    private final Instant createdAt;
    private final Instant expiresAt;
    private Instant lastUsedAt;
    private Instant revokedAt;

    private PersonalAccessToken(UUID id, UUID userId, String name, String tokenHash, String tokenHint, TokenScope scope,
                                Instant createdAt, Instant expiresAt, Instant lastUsedAt, Instant revokedAt) {
        this.id = id;
        this.userId = userId;
        this.name = name;
        this.tokenHash = tokenHash;
        this.tokenHint = tokenHint;
        this.scope = scope;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.lastUsedAt = lastUsedAt;
        this.revokedAt = revokedAt;
    }

    public static PersonalAccessToken issue(UUID userId, String name, String rawToken, String tokenHash, TokenScope scope,
                                            Instant createdAt, Instant expiresAt) {
        String trimmed = name == null ? "" : name.trim();

        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME_LENGTH) {
            throw new BusinessRuleException("The token name must have 1 to " + MAX_NAME_LENGTH + " characters");
        }

        if (scope == null) {
            throw new BusinessRuleException("The token scope is required");
        }

        if (expiresAt != null && !expiresAt.isAfter(createdAt)) {
            throw new BusinessRuleException("The token must expire in the future");
        }

        String hint = rawToken.substring(rawToken.length() - HINT_LENGTH);

        return new PersonalAccessToken(UUID.randomUUID(), userId, trimmed, tokenHash, hint, scope, createdAt, expiresAt,
                null, null);
    }

    public static PersonalAccessToken restore(UUID id, UUID userId, String name, String tokenHash, String tokenHint,
                                              TokenScope scope, Instant createdAt, Instant expiresAt,
                                              Instant lastUsedAt, Instant revokedAt) {
        return new PersonalAccessToken(id, userId, name, tokenHash, tokenHint, scope, createdAt, expiresAt, lastUsedAt,
                revokedAt);
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && (expiresAt == null || now.isBefore(expiresAt));
    }

    public void revoke(Instant at) {
        if (revokedAt == null) {
            revokedAt = at;
        }
    }

    public boolean shouldTouch(Instant now) {
        return lastUsedAt == null || !now.isBefore(lastUsedAt.plus(TOUCH_INTERVAL));
    }

    public void touch(Instant at) {
        lastUsedAt = at;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public String getTokenHash() { return tokenHash; }
    public String getTokenHint() { return tokenHint; }
    public TokenScope getScope() { return scope; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getLastUsedAt() { return lastUsedAt; }
    public Instant getRevokedAt() { return revokedAt; }
}
