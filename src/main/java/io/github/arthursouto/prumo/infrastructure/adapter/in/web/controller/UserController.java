package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.ChangeAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.ChangePasswordUseCase;
import io.github.arthursouto.prumo.application.port.in.GetCurrentUserUseCase;
import io.github.arthursouto.prumo.application.port.in.RemoveAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.UpdateProfileUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangeAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.ChangePasswordCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetCurrentUserQuery;
import io.github.arthursouto.prumo.application.port.in.command.RemoveAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateProfileCommand;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.UserApi;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.ChangePasswordRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.UpdateProfileRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.UserResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;

@RestController
public class UserController implements UserApi {

    private final GetCurrentUserUseCase getCurrentUser;
    private final UpdateProfileUseCase updateProfile;
    private final ChangePasswordUseCase changePassword;
    private final ChangeAvatarUseCase changeAvatar;
    private final RemoveAvatarUseCase removeAvatar;

    public UserController(GetCurrentUserUseCase getCurrentUser,
                          UpdateProfileUseCase updateProfile,
                          ChangePasswordUseCase changePassword,
                          ChangeAvatarUseCase changeAvatar,
                          RemoveAvatarUseCase removeAvatar) {
        this.getCurrentUser = getCurrentUser;
        this.updateProfile = updateProfile;
        this.changePassword = changePassword;
        this.changeAvatar = changeAvatar;
        this.removeAvatar = removeAvatar;
    }

    @Override
    public UserResponse me(Authentication authentication) {
        return UserResponse.from(getCurrentUser.execute(new GetCurrentUserQuery(userId(authentication))));
    }

    @Override
    public UserResponse updateProfile(Authentication authentication, UpdateProfileRequest request) {
        return UserResponse.from(updateProfile.execute(new UpdateProfileCommand(userId(authentication), request.name())));
    }

    @Override
    public ResponseEntity<Void> changePassword(Authentication authentication, ChangePasswordRequest request) {
        changePassword.execute(new ChangePasswordCommand(userId(authentication), request.currentPassword(), request.newPassword()));

        return ResponseEntity.noContent().build();
    }

    @Override
    public UserResponse changeAvatar(Authentication authentication, MultipartFile file) {
        try {
            return UserResponse.from(changeAvatar.execute(new ChangeAvatarCommand(userId(authentication), file.getInputStream())));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Override
    public UserResponse removeAvatar(Authentication authentication) {
        return UserResponse.from(removeAvatar.execute(new RemoveAvatarCommand(userId(authentication))));
    }

    private static UUID userId(Authentication authentication) {
        return UUID.fromString(authentication.getName());
    }
}
