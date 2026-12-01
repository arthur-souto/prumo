package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "The name shown to others")
public record UpdateProfileRequest(
        @Schema(example = "Ada Lovelace")
        @NotBlank @Size(max = 150) String name
) {
}
