package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.exceptions.WrongPasswordException;
import io.github.arthursouto.prumo.application.port.in.ChangeAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.ChangePasswordUseCase;
import io.github.arthursouto.prumo.application.port.in.GetCurrentUserUseCase;
import io.github.arthursouto.prumo.application.port.in.RemoveAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.UpdateProfileUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangePasswordCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetCurrentUserQuery;
import io.github.arthursouto.prumo.application.port.in.command.RemoveAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateProfileCommand;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock
    private GetCurrentUserUseCase getCurrentUser;

    @Mock
    private UpdateProfileUseCase updateProfile;

    @Mock
    private ChangePasswordUseCase changePassword;

    @Mock
    private ChangeAvatarUseCase changeAvatar;

    @Mock
    private RemoveAvatarUseCase removeAvatar;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new UserController(getCurrentUser, updateProfile, changePassword, changeAvatar, removeAvatar))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void meReturnsTheAuthenticatedUserWithoutSensitiveData() throws Exception {
        User user = User.registerLocal("Arthur", "arthur@prumo.io", "hashed");
        when(getCurrentUser.execute(new GetCurrentUserQuery(user.getId()))).thenReturn(user);

        mockMvc.perform(get("/api/v1/users/me").principal(authenticationOf(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.name").value("Arthur"))
                .andExpect(jsonPath("$.email").value("arthur@prumo.io"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.hasPassword").value(true))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void meReturnsNotFoundWhenTheUserOfTheTokenNoLongerExists() throws Exception {
        UUID userId = UUID.randomUUID();
        when(getCurrentUser.execute(new GetCurrentUserQuery(userId)))
                .thenThrow(new ResourceNotFoundException("User not found"));

        mockMvc.perform(get("/api/v1/users/me").principal(authenticationOf(userId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("User not found"));
    }

    @Test
    void theNameIsChanged() throws Exception {
        User user = User.registerExternal("Ada Lovelace", "ada@example.com", null);
        when(updateProfile.execute(new UpdateProfileCommand(user.getId(), "Ada Lovelace"))).thenReturn(user);

        mockMvc.perform(put("/api/v1/users/me").principal(authenticationOf(user.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ada Lovelace\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ada Lovelace"))
                .andExpect(jsonPath("$.hasPassword").value(false));
    }

    @Test
    void aBlankOrLongNameIsRejected() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/users/me").principal(authenticationOf(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        mockMvc.perform(put("/api/v1/users/me").principal(authenticationOf(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + "a".repeat(151) + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(updateProfile);
    }

    @Test
    void thePasswordIsChanged() throws Exception {
        UUID userId = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/users/me/password").principal(authenticationOf(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"old-pass\",\"newPassword\":\"new-password\"}"))
                .andExpect(status().isNoContent());

        verify(changePassword).execute(new ChangePasswordCommand(userId, "old-pass", "new-password"));
    }

    @Test
    void aWrongCurrentPasswordIsAFieldError() throws Exception {
        UUID userId = UUID.randomUUID();
        doThrow(new WrongPasswordException()).when(changePassword).execute(any());

        mockMvc.perform(put("/api/v1/users/me/password").principal(authenticationOf(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"new-password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currentPassword"));
    }

    @Test
    void aShortNewPasswordIsRejected() throws Exception {
        mockMvc.perform(put("/api/v1/users/me/password").principal(authenticationOf(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"old-pass\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));

        verifyNoInteractions(changePassword);
    }

    @Test
    void thePictureIsUploadedAsMultipart() throws Exception {
        User user = User.registerLocal("Ada", "ada@example.com", "hashed");
        user.changeAvatarUrl("/api/v1/avatars/" + UUID.randomUUID());
        when(changeAvatar.execute(argThat(command -> command.userId().equals(user.getId())))).thenReturn(user);

        mockMvc.perform(multipart("/api/v1/users/me/avatar")
                        .file(new MockMultipartFile("file", "me.png", "image/png", new byte[]{1, 2, 3}))
                        .principal(authenticationOf(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").value(user.getAvatarUrl()));
    }

    @Test
    void aPictureThatIsNotAnImageIs415() throws Exception {
        when(changeAvatar.execute(any())).thenThrow(new EvidenceRejectedException(EvidenceRejection.UNSUPPORTED_TYPE, "Only PNG, JPEG and WebP images are accepted"));

        mockMvc.perform(multipart("/api/v1/users/me/avatar")
                        .file(new MockMultipartFile("file", "me.gif", "image/gif", new byte[]{1}))
                        .principal(authenticationOf(UUID.randomUUID())))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_TYPE"));
    }

    @Test
    void thePictureIsRemoved() throws Exception {
        User user = User.registerLocal("Ada", "ada@example.com", "hashed");
        when(removeAvatar.execute(new RemoveAvatarCommand(user.getId()))).thenReturn(user);

        mockMvc.perform(delete("/api/v1/users/me/avatar").principal(authenticationOf(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarUrl").isEmpty());
    }

    private static UsernamePasswordAuthenticationToken authenticationOf(UUID userId) {
        return UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, List.of());
    }
}
