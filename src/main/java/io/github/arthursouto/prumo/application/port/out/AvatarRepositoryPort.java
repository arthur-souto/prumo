package io.github.arthursouto.prumo.application.port.out;

import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;

import java.util.Optional;
import java.util.UUID;

/** The uploaded profile pictures. A picture is never changed: a new upload is a new id. */
public interface AvatarRepositoryPort {

    void save(StoredAvatar avatar);

    Optional<StoredAvatar> findById(UUID id);

    /** Removing an id that holds nothing is not an error. */
    void deleteById(UUID id);
}
