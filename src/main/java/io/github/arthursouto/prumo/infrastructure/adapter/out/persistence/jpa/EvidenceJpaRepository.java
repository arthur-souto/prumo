package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.EvidenceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface EvidenceJpaRepository extends JpaRepository<EvidenceEntity, UUID> {

    List<EvidenceEntity> findByStoryIdOrderByCreatedAtAsc(UUID storyId);

    @Modifying
    @Query("update EvidenceEntity e set e.criterionId = null where e.storyId = :storyId and e.criterionId is not null and e.criterionId not in :kept")
    int unlinkCriteriaNotIn(@Param("storyId") UUID storyId, @Param("kept") Collection<UUID> kept);

    @Modifying
    @Query("update EvidenceEntity e set e.criterionId = null where e.storyId = :storyId and e.criterionId is not null")
    int unlinkAllCriteria(@Param("storyId") UUID storyId);

    @Query("select e.storageKey from EvidenceEntity e where e.workspaceId = :workspaceId")
    List<String> findStorageKeysOfWorkspace(@Param("workspaceId") UUID workspaceId);

    @Query("select e.storageKey from EvidenceEntity e where e.storageKey in :keys")
    List<String> findExistingStorageKeys(@Param("keys") Collection<String> keys);
}
