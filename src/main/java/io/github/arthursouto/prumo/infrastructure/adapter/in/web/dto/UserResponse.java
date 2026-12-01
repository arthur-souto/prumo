package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.user.Role;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Public data of a user")
public record UserResponse(
        UUID id,
        String name,
        String email,
        Role role,
        String avatarUrl,
        @Schema(description = "False for an account that only signs in with GitHub") boolean hasPassword,
        Instant createdAt
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getAvatarUrl(),
                user.hasPassword(),
                user.getCreatedAt()
        );
    }
}
