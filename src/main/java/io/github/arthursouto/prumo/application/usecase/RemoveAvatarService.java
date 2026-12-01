package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RemoveAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RemoveAvatarCommand;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.model.user.User;

public class RemoveAvatarService implements RemoveAvatarUseCase {

    private final UserRepositoryPort userRepository;
    private final AvatarImages images;

    public RemoveAvatarService(UserRepositoryPort userRepository, AvatarImages images) {
        this.userRepository = userRepository;
        this.images = images;
    }

    @Override
    public User execute(RemoveAvatarCommand command) {
        User user = Users.find(userRepository, command.userId());
        String previous = user.getAvatarUrl();

        if (previous == null) {
            return user;
        }

        user.changeAvatarUrl(null);
        User saved = userRepository.save(user);
        images.discard(previous);

        return saved;
    }
}
