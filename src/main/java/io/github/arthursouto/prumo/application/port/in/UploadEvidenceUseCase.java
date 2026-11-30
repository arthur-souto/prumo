package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.UploadEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;

public interface UploadEvidenceUseCase {

    EvidenceView execute(UploadEvidenceCommand command);
}
