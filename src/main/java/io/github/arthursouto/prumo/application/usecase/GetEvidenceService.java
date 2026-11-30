package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.GetEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceQuery;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;

public class GetEvidenceService implements GetEvidenceUseCase {

    private final EvidenceAccess evidences;
    private final EvidenceAuthors authors;

    public GetEvidenceService(EvidenceAccess evidences, EvidenceAuthors authors) {
        this.evidences = evidences;
        this.authors = authors;
    }

    @Override
    public EvidenceView execute(GetEvidenceQuery query) {
        return authors.view(query.userId(), evidences.visibleTo(query.userId(), query.workspaceId(), query.evidenceId()));
    }
}
