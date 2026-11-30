package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidenceRepositoryPort {

    Evidence save(Evidence evidence);

    Optional<Evidence> findById(UUID id);

    void delete(Evidence evidence);

    /** The evidences of a story, oldest first. */
    List<Evidence> findOfStory(UUID storyId);
}
