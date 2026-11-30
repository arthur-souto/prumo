package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.GetEvidenceQuery;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;

public interface GetEvidenceUseCase {

    EvidenceView execute(GetEvidenceQuery query);
}
