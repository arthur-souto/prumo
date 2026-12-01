package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.WrongPasswordException;
import io.github.arthursouto.prumo.application.port.in.ChangePasswordUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangePasswordCommand;
import io.github.arthursouto.prumo.application.port.out.PasswordHasherPort;
import io.github.arthursouto.prumo.application.port.out.RefreshTokenRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.user.User;

import java.time.Clock;

public class ChangePasswordService implements ChangePasswordUseCase {

    private final UserRepositoryPort userRepository;
    private final PasswordHasherPort passwordHasher;
    private final RefreshTokenRepositoryPort refreshTokenRepository;
    private final Clock clock;

    public ChangePasswordService(UserRepositoryPort userRepository,
                                 PasswordHasherPort passwordHasher,
                                 RefreshTokenRepositoryPort refreshTokenRepository,
                                 Clock clock) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Override
    public void execute(ChangePasswordCommand command) {
        User user = Users.find(userRepository, command.userId());

        if (!user.hasPassword()) {
            throw new BusinessRuleException("This account signs in with GitHub and has no password");
        }
        if (!passwordHasher.matches(command.currentPassword(), user.getPasswordHash())) {
            throw new WrongPasswordException();
        }

        user.changePasswordHash(passwordHasher.hash(command.newPassword()));
        userRepository.save(user);
        refreshTokenRepository.revokeAllOfUser(user.getId(), clock.instant());
    }
}
