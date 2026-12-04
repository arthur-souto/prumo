package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.auth.TokenScope;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** expiresInDays null: never expires. */
public record CreatePersonalAccessTokenRequest(
        @NotBlank @Size(max = 80) String name,
        @NotNull TokenScope scope,
        @Min(1) @Max(365) Integer expiresInDays
) {
}
