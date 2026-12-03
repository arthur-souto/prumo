package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "An image attached to a story. The file is downloaded from the content endpoint, never from a public URL")
public record EvidenceResponse(
        UUID id,
        @Schema(description = "The subtask it was attached to; null when it was attached to the story itself") String subtaskKey,
        @Schema(description = "The acceptance criterion it proves; null when it is about the story as a whole") UUID criterionId,
        @Schema(example = "image/png") String contentType,
        @Schema(description = "Size in bytes") long size,
        @Schema(description = "SHA-256 of the stored file, in hex") String sha256,
        UUID authorId,
        @Schema(description = "Null when the author's account no longer exists") String authorName,
        String authorAvatarUrl,
        Instant createdAt,
        @Schema(description = "True when the caller uploaded it") boolean mine,
        @Schema(description = "True when the caller can remove it: its author or an owner or admin of the workspace") boolean removable
) {

    public static EvidenceResponse from(EvidenceView view, UUID callerId) {
        Evidence evidence = view.evidence();

        return new EvidenceResponse(
                evidence.getId(),
                view.subtaskKey(),
                evidence.getCriterionId(),
                evidence.getContentType(),
                evidence.getSize(),
                evidence.getSha256(),
                evidence.getAuthorId(),
                view.authorName(),
                view.authorAvatarUrl(),
                evidence.getCreatedAt(),
                evidence.isUploadedBy(callerId),
                view.removable()
        );
    }
}
