package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.domain.model.evidence.Evidence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface EvidenceRepositoryPort {

    Evidence save(Evidence evidence);

    Optional<Evidence> findById(UUID id);

    void delete(Evidence evidence);

    /** The evidences of a story, oldest first. */
    List<Evidence> findOfStory(UUID storyId);

    /** Unties the story's evidences from any criterion that is not among the given ones (they were removed). */
    void unlinkCriteriaNotIn(UUID storyId, Collection<UUID> criterionIds);

    /** The storage keys of every evidence in the workspace. */
    List<String> findKeysOfWorkspace(UUID workspaceId);

    /** Which of the given storage keys belong to an evidence. */
    Set<String> findExistingKeys(Collection<String> keys);

    long count();
}
