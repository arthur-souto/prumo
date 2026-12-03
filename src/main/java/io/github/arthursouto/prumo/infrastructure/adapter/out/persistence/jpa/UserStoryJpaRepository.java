package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.UserStoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserStoryJpaRepository extends JpaRepository<UserStoryEntity, UUID> {

    Optional<UserStoryEntity> findByWorkspaceIdAndStoryKey(UUID workspaceId, String storyKey);

    List<UserStoryEntity> findByWorkspaceId(UUID workspaceId);

    List<UserStoryEntity> findByColumnId(UUID columnId);

    List<UserStoryEntity> findBySprintIdIn(Collection<UUID> sprintIds);

    List<UserStoryEntity> findByWorkspaceIdAndStoryKeyIn(UUID workspaceId, Collection<String> storyKeys);

    long countByWorkspaceId(UUID workspaceId);

    @Query("select new io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.ColumnStoryCount(s.columnId, count(s)) "
            + "from UserStoryEntity s where s.workspaceId in :workspaceIds group by s.columnId")
    List<ColumnStoryCount> countByColumn(@Param("workspaceIds") Collection<UUID> workspaceIds);

    @Query(value = """
            UPDATE user_stories SET assignee_id = NULL, updated_at = now(), version = version + 1
            WHERE workspace_id = :workspaceId AND assignee_id = :userId
            RETURNING id
            """, nativeQuery = true)
    List<UUID> unassignAll(@Param("workspaceId") UUID workspaceId, @Param("userId") UUID userId);
}
