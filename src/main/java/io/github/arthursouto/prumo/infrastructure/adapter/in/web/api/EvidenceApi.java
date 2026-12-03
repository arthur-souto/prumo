package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.EvidenceResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.LinkEvidenceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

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

    @Operation(summary = "Attach an image to a story",
            description = "PNG, JPEG or WebP, checked by the file's content and not by its name or declared type. "
                    + "Too large: 413. Not an accepted image: 415. The response's code property says which.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping(value = "/stories/{key}/evidences", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<EvidenceResponse> upload(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable String key,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "An acceptance criterion of the story to tie it to") @RequestParam(required = false) UUID criterionId
    );

    @Operation(summary = "List the evidences of a subtask", description = "Oldest first.", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/subtasks/{key}/evidences")
    List<EvidenceResponse> ofSubtask(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable String key
    );

    @Operation(summary = "Attach an image to a subtask",
            description = "Same rules as attaching to a story. The evidence also shows up on the subtask's story, and stays "
                    + "there if the subtask is removed.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping(value = "/subtasks/{key}/evidences", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<EvidenceResponse> uploadToSubtask(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable String key,
            @RequestPart("file") MultipartFile file,
            @Parameter(description = "An acceptance criterion of the subtask's story to tie it to") @RequestParam(required = false) UUID criterionId
    );

    @Operation(summary = "Download an evidence's image",
            description = "Same access as the story. Streams the file, or redirects (302) to a temporary URL when the storage driver offers one.",
            security = @SecurityRequirement(name = "bearerAuth"),
            responses = @ApiResponse(responseCode = "200", content = {
                    @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
                    @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
                    @Content(mediaType = "image/webp", schema = @Schema(type = "string", format = "binary"))
            }))
    @GetMapping("/evidences/{evidenceId}/content")
    ResponseEntity<Resource> content(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID evidenceId
    );

    @Operation(summary = "Get an evidence", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/evidences/{evidenceId}")
    EvidenceResponse get(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID evidenceId
    );

    @Operation(summary = "Tie an evidence to an acceptance criterion",
            description = "The criterion must belong to the evidence's story; otherwise 404. Any member can do it.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/evidences/{evidenceId}/criterion")
    EvidenceResponse link(
            @Parameter(hidden = true) Authentication authentication,
            @PathVariable UUID workspaceId,
            @PathVariable UUID evidenceId,
            @Valid @RequestBody LinkEvidenceRequest request
    );

    @Operation(summary = "Untie an evidence from its acceptance criterion",
            description = "It stays on the story. Removing a criterion from the story unties its evidences the same way.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/evidences/{evidenceId}/criterion")
    EvidenceResponse unlink(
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
