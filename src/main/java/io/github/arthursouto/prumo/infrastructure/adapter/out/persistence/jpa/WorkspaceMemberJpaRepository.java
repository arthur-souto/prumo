package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.WorkspaceMemberEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface WorkspaceMemberJpaRepository extends JpaRepository<WorkspaceMemberEntity, UUID> {

    List<WorkspaceMemberEntity> findByUserId(UUID userId);

    List<WorkspaceMemberEntity> findByWorkspaceId(UUID workspaceId);

    List<WorkspaceMemberEntity> findByWorkspaceIdIn(Collection<UUID> workspaceIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WorkspaceMemberEntity m where m.workspaceId = :workspaceId and m.userId = :userId")
    int deleteByWorkspaceIdAndUserId(@Param("workspaceId") UUID workspaceId, @Param("userId") UUID userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WorkspaceMemberEntity m set m.role = :role where m.workspaceId = :workspaceId and m.userId = :userId")
    int updateRole(@Param("workspaceId") UUID workspaceId, @Param("userId") UUID userId, @Param("role") WorkspaceRole role);
}
