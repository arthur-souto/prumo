package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ChangeAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangeAvatarCommand;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.model.user.User;

public class ChangeAvatarService implements ChangeAvatarUseCase {

    private final UserRepositoryPort userRepository;
    private final AvatarImages images;

    public ChangeAvatarService(UserRepositoryPort userRepository, AvatarImages images) {
        this.userRepository = userRepository;
        this.images = images;
    }

    @Override
    public User execute(ChangeAvatarCommand command) {
        User user = Users.find(userRepository, command.userId());
        String previous = user.getAvatarUrl();
        String url = images.store(command.content());
        User saved;

        user.changeAvatarUrl(url);

        try {
            saved = userRepository.save(user);
        } catch (RuntimeException exception) {
            images.discard(url);
            throw exception;
        }

        images.discard(previous);

        return saved;
    }
}
