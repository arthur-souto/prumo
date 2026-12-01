package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "The current password and the new one")
public record ChangePasswordRequest(
        @NotBlank @Size(max = 72) String currentPassword,
        @Schema(minLength = 8, maxLength = 72)
        @NotBlank @Size(min = 8, max = 72) String newPassword
) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
    }
}
