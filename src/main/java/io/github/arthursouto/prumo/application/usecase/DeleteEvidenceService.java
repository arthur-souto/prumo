package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;

public class DeleteEvidenceService implements DeleteEvidenceUseCase {

    private final EvidenceAccess evidences;
    private final EvidenceRepositoryPort evidenceRepository;

    public DeleteEvidenceService(EvidenceAccess evidences, EvidenceRepositoryPort evidenceRepository) {
        this.evidences = evidences;
        this.evidenceRepository = evidenceRepository;
    }

    @Override
    public void execute(DeleteEvidenceCommand command) {
        evidenceRepository.delete(evidences.ownedBy(command.userId(), command.workspaceId(), command.evidenceId()));
    }
}
