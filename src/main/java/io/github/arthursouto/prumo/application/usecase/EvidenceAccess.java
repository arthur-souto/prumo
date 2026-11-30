package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

import java.util.UUID;

/** Finds an evidence for a member of its workspace, and checks that the user uploaded it before it is changed. */
public class EvidenceAccess {

    private final WorkspaceAccess access;
    private final EvidenceRepositoryPort evidenceRepository;

    public EvidenceAccess(WorkspaceAccess access, EvidenceRepositoryPort evidenceRepository) {
        this.access = access;
        this.evidenceRepository = evidenceRepository;
    }

    public Evidence visibleTo(UUID userId, UUID workspaceId, UUID evidenceId) {
        access.member(userId, workspaceId);

        return evidenceRepository.findById(evidenceId)
                .filter(found -> found.getWorkspaceId().equals(workspaceId))
                .orElseThrow(() -> new ResourceNotFoundException("Evidence not found"));
    }

    public Evidence ownedBy(UUID userId, UUID workspaceId, UUID evidenceId) {
        Evidence evidence = visibleTo(userId, workspaceId, evidenceId);

        if (!evidence.isUploadedBy(userId)) {
            throw new ForbiddenException("Only the author can change this evidence");
        }

        return evidence;
    }
}
