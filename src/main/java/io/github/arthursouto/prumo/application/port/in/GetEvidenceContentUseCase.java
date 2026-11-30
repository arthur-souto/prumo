package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceContentQuery;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceContent;

public interface GetEvidenceContentUseCase {

    EvidenceContent execute(GetEvidenceContentQuery query);
}
