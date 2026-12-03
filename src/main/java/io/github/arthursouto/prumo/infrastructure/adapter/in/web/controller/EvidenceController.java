package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.DeleteEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.GetEvidenceContentUseCase;
import io.github.arthursouto.prumo.application.port.in.GetEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.LinkEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.ListEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.UploadEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceContentQuery;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceQuery;
import io.github.arthursouto.prumo.application.port.in.command.LinkEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.ListEvidencesQuery;
import io.github.arthursouto.prumo.application.port.in.command.UploadEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceContent;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.EvidenceApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.EvidenceResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.LinkEvidenceRequest;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@RestController
public class EvidenceController implements EvidenceApi {

    private static final CacheControl PRIVATE_CACHE = CacheControl.maxAge(Duration.ofHours(1)).cachePrivate();

    private final ListEvidencesUseCase listEvidences;
    private final GetEvidenceUseCase getEvidence;
    private final UploadEvidenceUseCase uploadEvidence;
    private final GetEvidenceContentUseCase getEvidenceContent;
    private final LinkEvidenceUseCase linkEvidence;
    private final DeleteEvidenceUseCase deleteEvidence;

    public EvidenceController(ListEvidencesUseCase listEvidences,
                              GetEvidenceUseCase getEvidence,
                              UploadEvidenceUseCase uploadEvidence,
                              GetEvidenceContentUseCase getEvidenceContent,
                              LinkEvidenceUseCase linkEvidence,
                              DeleteEvidenceUseCase deleteEvidence) {
        this.listEvidences = listEvidences;
        this.getEvidence = getEvidence;
        this.uploadEvidence = uploadEvidence;
        this.getEvidenceContent = getEvidenceContent;
        this.linkEvidence = linkEvidence;
        this.deleteEvidence = deleteEvidence;
    }

    @Override
    public List<EvidenceResponse> ofStory(Authentication authentication, UUID workspaceId, String key) {
        return list(new ListEvidencesQuery(userId(authentication), workspaceId, key, null));
    }

    @Override
    public List<EvidenceResponse> ofSubtask(Authentication authentication, UUID workspaceId, String key) {
        return list(new ListEvidencesQuery(userId(authentication), workspaceId, null, key));
    }

    @Override
    public ResponseEntity<EvidenceResponse> upload(Authentication authentication, UUID workspaceId, String key, MultipartFile file, UUID criterionId) {
        return attach(userId(authentication), workspaceId, key, null, file, criterionId);
    }

    @Override
    public ResponseEntity<EvidenceResponse> uploadToSubtask(Authentication authentication, UUID workspaceId, String key, MultipartFile file, UUID criterionId) {
        return attach(userId(authentication), workspaceId, null, key, file, criterionId);
    }

    private List<EvidenceResponse> list(ListEvidencesQuery query) {
        return listEvidences.execute(query).stream()
                .map(view -> EvidenceResponse.from(view, query.userId()))
                .toList();
    }

    private ResponseEntity<EvidenceResponse> attach(UUID userId, UUID workspaceId, String storyKey, String subtaskKey,
                                                    MultipartFile file, UUID criterionId) {
        EvidenceResponse created;

        try {
            created = EvidenceResponse.from(uploadEvidence.execute(
                    new UploadEvidenceCommand(userId, workspaceId, storyKey, subtaskKey, criterionId, file.getInputStream())), userId);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @Override
    public ResponseEntity<Resource> content(Authentication authentication, UUID workspaceId, UUID evidenceId) {
        EvidenceContent content = getEvidenceContent.execute(new GetEvidenceContentQuery(userId(authentication), workspaceId, evidenceId));

        if (content.signedUrl() != null) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(content.signedUrl())
                    .cacheControl(CacheControl.noStore())
                    .build();
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.evidence().getContentType()))
                .contentLength(content.file().size())
                .cacheControl(PRIVATE_CACHE)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(content.evidence().getStorageKey().substring(content.evidence().getStorageKey().lastIndexOf('/') + 1))
                        .build()
                        .toString())
                .body(new InputStreamResource(content.file().content()));
    }

    @Override
    public EvidenceResponse get(Authentication authentication, UUID workspaceId, UUID evidenceId) {
        UUID userId = userId(authentication);

        return EvidenceResponse.from(getEvidence.execute(new GetEvidenceQuery(userId, workspaceId, evidenceId)), userId);
    }

    @Override
    public EvidenceResponse link(Authentication authentication, UUID workspaceId, UUID evidenceId, LinkEvidenceRequest request) {
        UUID userId = userId(authentication);

        return EvidenceResponse.from(linkEvidence.execute(new LinkEvidenceCommand(userId, workspaceId, evidenceId, request.criterionId())), userId);
    }

    @Override
    public EvidenceResponse unlink(Authentication authentication, UUID workspaceId, UUID evidenceId) {
        UUID userId = userId(authentication);

        return EvidenceResponse.from(linkEvidence.execute(new LinkEvidenceCommand(userId, workspaceId, evidenceId, null)), userId);
    }

    @Override
    public ResponseEntity<Void> delete(Authentication authentication, UUID workspaceId, UUID evidenceId) {
        deleteEvidence.execute(new DeleteEvidenceCommand(userId(authentication), workspaceId, evidenceId));

        return ResponseEntity.noContent().build();
    }

    private static UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
