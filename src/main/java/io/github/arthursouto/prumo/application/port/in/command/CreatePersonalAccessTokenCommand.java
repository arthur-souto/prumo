package io.github.arthursouto.prumo.application.port.in.command;

import io.github.arthursouto.prumo.domain.model.auth.TokenScope;

import java.util.UUID;

/** {@code expiresInDays} null: the token never expires. */
public record CreatePersonalAccessTokenCommand(UUID userId, String name, TokenScope scope, Integer expiresInDays) {
}
