package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

import java.net.URI;

/** How to deliver an evidence's file: a temporary URL to redirect to, or the open file to stream. Exactly one is set. */
public record EvidenceContent(Evidence evidence, URI signedUrl, StoredFile file) {

    public static EvidenceContent redirect(Evidence evidence, URI signedUrl) {
        return new EvidenceContent(evidence, signedUrl, null);
    }

    public static EvidenceContent stream(Evidence evidence, StoredFile file) {
        return new EvidenceContent(evidence, null, file);
    }
}
