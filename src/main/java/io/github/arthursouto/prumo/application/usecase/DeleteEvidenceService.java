package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

/** The record goes first: if removing the file fails, what is left is an orphan file, never a record without its file. */
public class DeleteEvidenceService implements DeleteEvidenceUseCase {

    private final EvidenceAccess evidences;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final ActivityLog activity;
    private final EvidenceSubtasks subtasks;

    public DeleteEvidenceService(EvidenceAccess evidences, EvidenceRepositoryPort evidenceRepository, EvidenceStoragePort storage, ActivityLog activity,
                                 EvidenceSubtasks subtasks) {
        this.evidences = evidences;
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.activity = activity;
        this.subtasks = subtasks;
    }

    @Override
    public void execute(DeleteEvidenceCommand command) {
        Evidence evidence = evidences.removableBy(command.userId(), command.workspaceId(), command.evidenceId());

        evidenceRepository.delete(evidence);
        activity.record(evidence.getWorkspaceId(), evidence.getStoryId(), subtasks.key(evidence), Actor.user(command.userId()), ActivityType.EVIDENCE_REMOVED,
                null, null);
        storage.delete(evidence.getStorageKey());
    }
}
