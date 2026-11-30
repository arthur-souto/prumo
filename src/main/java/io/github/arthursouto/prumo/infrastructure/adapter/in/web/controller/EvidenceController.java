package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.DeleteEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.GetEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.ListEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceQuery;
import io.github.arthursouto.prumo.application.port.in.command.ListEvidencesQuery;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.EvidenceApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.EvidenceResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class EvidenceController implements EvidenceApi {

    private final ListEvidencesUseCase listEvidences;
    private final GetEvidenceUseCase getEvidence;
    private final DeleteEvidenceUseCase deleteEvidence;

    public EvidenceController(ListEvidencesUseCase listEvidences, GetEvidenceUseCase getEvidence, DeleteEvidenceUseCase deleteEvidence) {
        this.listEvidences = listEvidences;
        this.getEvidence = getEvidence;
        this.deleteEvidence = deleteEvidence;
    }

    @Override
    public List<EvidenceResponse> ofStory(Authentication authentication, UUID workspaceId, String key) {
        UUID userId = userId(authentication);

        return listEvidences.execute(new ListEvidencesQuery(userId, workspaceId, key)).stream()
                .map(view -> EvidenceResponse.from(view, userId))
                .toList();
    }

    @Override
    public EvidenceResponse get(Authentication authentication, UUID workspaceId, UUID evidenceId) {
        UUID userId = userId(authentication);

        return EvidenceResponse.from(getEvidence.execute(new GetEvidenceQuery(userId, workspaceId, evidenceId)), userId);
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
