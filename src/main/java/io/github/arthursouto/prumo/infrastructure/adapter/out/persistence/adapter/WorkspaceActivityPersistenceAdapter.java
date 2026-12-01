package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.WorkspaceActivityRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.WorkspaceActivityJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper.WorkspaceActivityMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Component
public class WorkspaceActivityPersistenceAdapter implements WorkspaceActivityRepositoryPort {

    private final WorkspaceActivityJpaRepository repository;

    public WorkspaceActivityPersistenceAdapter(WorkspaceActivityJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public WorkspaceActivity save(WorkspaceActivity activity) {
        return WorkspaceActivityMapper.toDomain(repository.save(WorkspaceActivityMapper.toEntity(activity)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceActivity> findByWorkspaceId(UUID workspaceId, int limit) {
        return repository.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId, PageRequest.of(0, limit)).stream()
                .map(WorkspaceActivityMapper::toDomain)
                .toList();
    }
}
