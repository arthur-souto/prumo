package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.EvidenceEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.EvidenceJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class EvidencePersistenceAdapter implements EvidenceRepositoryPort {

    private final EvidenceJpaRepository repository;

    public EvidencePersistenceAdapter(EvidenceJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Evidence save(Evidence evidence) {
        return toDomain(repository.saveAndFlush(toEntity(evidence)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Evidence> findById(UUID id) {
        return repository.findById(id).map(EvidencePersistenceAdapter::toDomain);
    }

    @Override
    @Transactional
    public void delete(Evidence evidence) {
        repository.deleteById(evidence.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Evidence> findOfStory(UUID storyId) {
        return repository.findByStoryIdOrderByCreatedAtAsc(storyId).stream()
                .map(EvidencePersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public void unlinkCriteriaNotIn(UUID storyId, Collection<UUID> criterionIds) {
        if (criterionIds.isEmpty()) {
            repository.unlinkAllCriteria(storyId);
        } else {
            repository.unlinkCriteriaNotIn(storyId, criterionIds);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> findKeysOfWorkspace(UUID workspaceId) {
        return repository.findStorageKeysOfWorkspace(workspaceId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> findExistingKeys(Collection<String> keys) {
        return keys.isEmpty() ? Set.of() : new HashSet<>(repository.findExistingStorageKeys(keys));
    }

    @Override
    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }

    private static EvidenceEntity toEntity(Evidence evidence) {
        EvidenceEntity entity = new EvidenceEntity();
        entity.setId(evidence.getId());
        entity.setWorkspaceId(evidence.getWorkspaceId());
        entity.setStoryId(evidence.getStoryId());
        entity.setCriterionId(evidence.getCriterionId());
        entity.setStorageKey(evidence.getStorageKey());
        entity.setContentType(evidence.getContentType());
        entity.setSize(evidence.getSize());
        entity.setSha256(evidence.getSha256());
        entity.setAuthorId(evidence.getAuthorId());
        entity.setCreatedAt(evidence.getCreatedAt());
        return entity;
    }

    private static Evidence toDomain(EvidenceEntity entity) {
        return Evidence.restore(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getStoryId(),
                entity.getCriterionId(),
                entity.getStorageKey(),
                entity.getContentType(),
                entity.getSize(),
                entity.getSha256(),
                entity.getAuthorId(),
                entity.getCreatedAt()
        );
    }
}
