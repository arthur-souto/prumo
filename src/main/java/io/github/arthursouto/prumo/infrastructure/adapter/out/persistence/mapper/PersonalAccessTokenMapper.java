package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper;

import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.PersonalAccessTokenEntity;

public final class PersonalAccessTokenMapper {

    private PersonalAccessTokenMapper() {
    }

    public static PersonalAccessTokenEntity toEntity(PersonalAccessToken token) {
        PersonalAccessTokenEntity entity = new PersonalAccessTokenEntity();
        entity.setId(token.getId());
        entity.setUserId(token.getUserId());
        entity.setName(token.getName());
        entity.setTokenHash(token.getTokenHash());
        entity.setTokenHint(token.getTokenHint());
        entity.setScope(token.getScope());
        entity.setCreatedAt(token.getCreatedAt());
        entity.setExpiresAt(token.getExpiresAt());
        entity.setLastUsedAt(token.getLastUsedAt());
        entity.setRevokedAt(token.getRevokedAt());
        return entity;
    }

    public static PersonalAccessToken toDomain(PersonalAccessTokenEntity entity) {
        return PersonalAccessToken.restore(
                entity.getId(),
                entity.getUserId(),
                entity.getName(),
                entity.getTokenHash(),
                entity.getTokenHint(),
                entity.getScope(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getLastUsedAt(),
                entity.getRevokedAt()
        );
    }
}