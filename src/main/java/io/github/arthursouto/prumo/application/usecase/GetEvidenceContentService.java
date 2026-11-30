package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.GetEvidenceContentUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceContentQuery;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceContent;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

import java.time.Duration;

/** Same access rule as the story: any member of the workspace can see its evidences. */
public class GetEvidenceContentService implements GetEvidenceContentUseCase {

    private final EvidenceAccess evidences;
    private final EvidenceStoragePort storage;
    private final Duration signedUrlTtl;

    public GetEvidenceContentService(EvidenceAccess evidences, EvidenceStoragePort storage, Duration signedUrlTtl) {
        this.evidences = evidences;
        this.storage = storage;
        this.signedUrlTtl = signedUrlTtl;
    }

    @Override
    public EvidenceContent execute(GetEvidenceContentQuery query) {
        Evidence evidence = evidences.visibleTo(query.userId(), query.workspaceId(), query.evidenceId());

        return storage.signedUrl(evidence.getStorageKey(), signedUrlTtl)
                .map(url -> EvidenceContent.redirect(evidence, url))
                .orElseGet(() -> EvidenceContent.stream(evidence, storage.get(evidence.getStorageKey())));
    }
}
