package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.CreatedPersonalAccessToken;

/** token is shown once: it is not stored and cannot be read again. */
public record CreatedPersonalAccessTokenResponse(String token, PersonalAccessTokenResponse details) {

    public static CreatedPersonalAccessTokenResponse from(CreatedPersonalAccessToken created) {
        return new CreatedPersonalAccessTokenResponse(created.rawToken(), PersonalAccessTokenResponse.from(created.token()));
    }
}
