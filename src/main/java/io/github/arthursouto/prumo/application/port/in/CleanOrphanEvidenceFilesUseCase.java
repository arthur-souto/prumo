package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.result.OrphanCleanup;

public interface CleanOrphanEvidenceFilesUseCase {

    OrphanCleanup execute();
}
