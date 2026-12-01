package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.application.port.out.AvatarRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.AvatarEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.AvatarJpaRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class AvatarPersistenceAdapter implements AvatarRepositoryPort {

    private final AvatarJpaRepository repository;

    public AvatarPersistenceAdapter(AvatarJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(StoredAvatar avatar) {
        AvatarEntity entity = new AvatarEntity();
        entity.setId(avatar.id());
        entity.setContent(avatar.content());
        entity.setContentType(avatar.contentType());
        entity.setCreatedAt(avatar.createdAt());
        repository.save(entity);
    }

    @Override
    public Optional<StoredAvatar> findById(UUID id) {
        return repository.findById(id)
                .map(entity -> new StoredAvatar(entity.getId(), entity.getContent(), entity.getContentType(), entity.getCreatedAt()));
    }

    @Override
    public void deleteById(UUID id) {
        repository.deleteById(id);
    }
}
