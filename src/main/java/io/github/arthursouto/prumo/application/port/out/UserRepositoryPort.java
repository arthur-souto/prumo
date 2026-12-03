package io.github.arthursouto.prumo.application.port.out;

import java.util.Collection;
import java.util.List;
import io.github.arthursouto.prumo.domain.model.user.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepositoryPort {

    User save(User user);

    Optional<User> findById(UUID id);

    List<User> findAllByIds(Collection<UUID> ids);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
