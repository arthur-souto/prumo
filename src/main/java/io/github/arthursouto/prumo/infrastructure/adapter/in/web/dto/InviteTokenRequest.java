package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "The token from an invite link. Sent in the body so it does not end up in access logs")
public record InviteTokenRequest(@NotBlank @Size(max = 128) String token) {

    @Override
    public String toString() {
        return "InviteTokenRequest[token=***]";
    }
}
