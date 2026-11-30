package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

/** The record goes first: if removing the file fails, what is left is an orphan file, never a record without its file. */
public class DeleteEvidenceService implements DeleteEvidenceUseCase {

    private final EvidenceAccess evidences;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;

    public DeleteEvidenceService(EvidenceAccess evidences, EvidenceRepositoryPort evidenceRepository, EvidenceStoragePort storage) {
        this.evidences = evidences;
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
    }

    @Override
    public void execute(DeleteEvidenceCommand command) {
        Evidence evidence = evidences.ownedBy(command.userId(), command.workspaceId(), command.evidenceId());

        evidenceRepository.delete(evidence);
        storage.delete(evidence.getStorageKey());
    }
}
