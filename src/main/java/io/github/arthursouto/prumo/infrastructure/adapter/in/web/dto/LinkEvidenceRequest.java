package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "The acceptance criterion an evidence proves")
public record LinkEvidenceRequest(
        @Schema(description = "An acceptance criterion of the evidence's own story") @NotNull UUID criterionId
) {
}
