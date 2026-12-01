package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.UpdateProfileUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UpdateProfileCommand;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.model.user.User;

public class UpdateProfileService implements UpdateProfileUseCase {

    private final UserRepositoryPort userRepository;

    public UpdateProfileService(UserRepositoryPort userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public User execute(UpdateProfileCommand command) {
        User user = Users.find(userRepository, command.userId());

        user.rename(command.name().strip());

        return userRepository.save(user);
    }
}
