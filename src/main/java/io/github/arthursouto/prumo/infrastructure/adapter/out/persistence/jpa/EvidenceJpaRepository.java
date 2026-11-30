package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.EvidenceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EvidenceJpaRepository extends JpaRepository<EvidenceEntity, UUID> {

    List<EvidenceEntity> findByStoryIdOrderByCreatedAtAsc(UUID storyId);
}
