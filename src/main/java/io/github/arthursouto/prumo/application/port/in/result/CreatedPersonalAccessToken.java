package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

/** The only place the token travels in clear: it is shown to the user once and never stored. */
public record CreatedPersonalAccessToken(PersonalAccessToken token, String rawToken) {
}
