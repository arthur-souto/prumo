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

    List<Evidence> findOfSubtask(UUID subtaskId);

    /** Unties the story's evidences from any criterion that is not among the given ones (they were removed). */
    void unlinkCriteriaNotIn(UUID storyId, Collection<UUID> criterionIds);

    /** The storage keys of every evidence in the workspace. */
    List<String> findKeysOfWorkspace(UUID workspaceId);

    /** Which of the given storage keys belong to an evidence. */
    Set<String> findExistingKeys(Collection<String> keys);

    long count();

    /** Up to {@code limit} evidences whose file has not gone through the conversion yet, by id, after the given one. */
    List<Evidence> findNotOptimized(UUID after, int limit);

    /**
     * Points the evidence at its converted file and marks it optimized, only if it still points at {@code currentKey}.
     * Returns false when the evidence was removed or changed meanwhile, so the caller drops the new file.
     */
    boolean replaceFile(UUID id, String currentKey, String newKey, String contentType, long size, String sha256);

    /** Marks the evidence as having gone through the conversion while keeping its file. */
    void markOptimized(UUID id);
}
