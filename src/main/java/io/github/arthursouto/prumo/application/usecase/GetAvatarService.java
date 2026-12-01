package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.GetAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetAvatarQuery;
import io.github.arthursouto.prumo.application.port.out.AvatarRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;

public class GetAvatarService implements GetAvatarUseCase {

    private final AvatarRepositoryPort avatarRepository;

    public GetAvatarService(AvatarRepositoryPort avatarRepository) {
        this.avatarRepository = avatarRepository;
    }

    @Override
    public StoredAvatar execute(GetAvatarQuery query) {
        return avatarRepository.findById(query.avatarId())
                .orElseThrow(() -> new ResourceNotFoundException("Avatar not found"));
    }
}
