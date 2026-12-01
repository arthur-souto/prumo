package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.user.User;

import java.util.UUID;

final class Users {

    private Users() {
    }

    static User find(UserRepositoryPort userRepository, UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
