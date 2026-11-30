package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.EvidenceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;
import java.util.UUID;

@Tag(name = "Evidences", description = "Images attached to stories as proof of work. Only the author removes an evidence")
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public interface EvidenceApi {

    @Operation(summary = "List the evidences of a story", description = "Oldest first.", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/stories/{key}/evidences")
    List<EvidenceResponse> ofStory(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable String key
    );

    @Operation(summary = "Get an evidence", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/evidences/{evidenceId}")
    EvidenceResponse get(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID evidenceId
    );

    @Operation(summary = "Remove an evidence", description = "Only its author can; anyone else gets 403.", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/evidences/{evidenceId}")
    ResponseEntity<Void> delete(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID evidenceId
    );
}
