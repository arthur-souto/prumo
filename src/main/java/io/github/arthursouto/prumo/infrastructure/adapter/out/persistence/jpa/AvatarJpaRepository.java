package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.AvatarEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AvatarJpaRepository extends JpaRepository<AvatarEntity, UUID> {
}
