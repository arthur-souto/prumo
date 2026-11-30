package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.LinkEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;

public interface LinkEvidenceUseCase {

    EvidenceView execute(LinkEvidenceCommand command);
}
