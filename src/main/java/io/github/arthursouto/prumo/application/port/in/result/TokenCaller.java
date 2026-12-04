package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.auth.TokenScope;

import java.util.UUID;

public record TokenCaller(UUID userId, UUID tokenId, TokenScope scope) {
}
