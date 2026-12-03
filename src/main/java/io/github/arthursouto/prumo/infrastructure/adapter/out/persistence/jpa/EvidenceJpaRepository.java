package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.EvidenceEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface EvidenceJpaRepository extends JpaRepository<EvidenceEntity, UUID> {

    List<EvidenceEntity> findByStoryIdOrderByCreatedAtAsc(UUID storyId);

    List<EvidenceEntity> findBySubtaskIdOrderByCreatedAtAsc(UUID subtaskId);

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

    @Query("select e from EvidenceEntity e where e.optimized = false order by e.id")
    List<EvidenceEntity> findNotOptimized(Pageable page);

    @Query("select e from EvidenceEntity e where e.optimized = false and e.id > :after order by e.id")
    List<EvidenceEntity> findNotOptimizedAfter(@Param("after") UUID after, Pageable page);

    @Modifying
    @Query("""
            update EvidenceEntity e
            set e.storageKey = :newKey, e.contentType = :contentType, e.size = :size, e.sha256 = :sha256, e.optimized = true
            where e.id = :id and e.storageKey = :currentKey""")
    int replaceFile(@Param("id") UUID id,
                    @Param("currentKey") String currentKey,
                    @Param("newKey") String newKey,
                    @Param("contentType") String contentType,
                    @Param("size") long size,
                    @Param("sha256") String sha256);

    @Modifying
    @Query("update EvidenceEntity e set e.optimized = true where e.id = :id")
    int markOptimized(@Param("id") UUID id);
}
