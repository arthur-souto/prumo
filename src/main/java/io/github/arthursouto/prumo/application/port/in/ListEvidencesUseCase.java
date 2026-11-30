package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.ListEvidencesQuery;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;

import java.util.List;

public interface ListEvidencesUseCase {

    List<EvidenceView> execute(ListEvidencesQuery query);
}
