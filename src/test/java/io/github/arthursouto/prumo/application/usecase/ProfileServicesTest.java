package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.exceptions.WrongPasswordException;
import io.github.arthursouto.prumo.application.port.in.command.ChangeAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.ChangePasswordCommand;
import io.github.arthursouto.prumo.application.port.in.command.ChangeWorkspaceAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetAvatarQuery;
import io.github.arthursouto.prumo.application.port.in.command.RemoveAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceAvatarCommand;
import io.github.arthursouto.prumo.application.port.in.command.UpdateProfileCommand;
import io.github.arthursouto.prumo.application.port.out.AvatarRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.ImageOptimizerPort;
import io.github.arthursouto.prumo.application.port.out.MediaTypeDetectorPort;
import io.github.arthursouto.prumo.application.port.out.PasswordHasherPort;
import io.github.arthursouto.prumo.application.port.out.RefreshTokenRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.result.OptimizedImage;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.user.Role;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServicesTest {

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @Mock
    private UserRepositoryPort userRepository;

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private PasswordHasherPort passwordHasher;

    @Mock
    private RefreshTokenRepositoryPort refreshTokenRepository;

    private final Map<UUID, StoredAvatar> avatars = new HashMap<>();
    private final AvatarRepositoryPort avatarRepository = new AvatarRepositoryPort() {
        @Override
        public void save(StoredAvatar avatar) {
            avatars.put(avatar.id(), avatar);
        }

        @Override
        public Optional<StoredAvatar> findById(UUID id) {
            return Optional.ofNullable(avatars.get(id));
        }

        @Override
        public void deleteById(UUID id) {
            avatars.remove(id);
        }
    };
    private final MediaTypeDetectorPort detector = head ->
            head.length >= 8 && Arrays.equals(Arrays.copyOf(head, 8), PNG_MAGIC) ? Optional.of("image/png") : Optional.empty();
    private ImageOptimizerPort optimizer = (content, contentType) -> Optional.empty();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private User local;
    private User github;
    private Workspace workspace;
    private final UUID adminId = UUID.randomUUID();
    private final UUID memberId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        local = User.restore(UUID.randomUUID(), "Ada", "ada@example.com", "hash(old-pass)", Role.USER, null, true, NOW, NOW);
        github = User.restore(UUID.randomUUID(), "Grace", "grace@example.com", null, Role.USER, "https://avatars.githubusercontent.com/u/1", true, NOW, NOW);
        Workspace base = Workspace.create("Acme", "acme", null, local.getId());
        workspace = Workspace.restore(base.getId(), base.getName(), base.getSlug(), null, null, local.getId(),
                List.of(base.getMembers().get(0),
                        WorkspaceMember.restore(UUID.randomUUID(), base.getId(), adminId, WorkspaceRole.ADMIN, NOW),
                        WorkspaceMember.restore(UUID.randomUUID(), base.getId(), memberId, WorkspaceRole.MEMBER, NOW)),
                NOW, NOW);

        lenient().when(userRepository.findById(any(UUID.class))).thenAnswer(invocation -> Optional.ofNullable(
                Map.of(local.getId(), local, github.getId(), github).get(invocation.<UUID>getArgument(0))));
        lenient().when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(workspaceRepository.findById(any(UUID.class))).thenAnswer(invocation ->
                Optional.of(workspace).filter(found -> found.getId().equals(invocation.getArgument(0))));
        lenient().when(workspaceRepository.save(any(Workspace.class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(passwordHasher.hash(anyString())).thenAnswer(invocation -> "hash(" + invocation.getArgument(0) + ")");
        lenient().when(passwordHasher.matches(anyString(), anyString())).thenAnswer(invocation ->
                ("hash(" + invocation.getArgument(0) + ")").equals(invocation.getArgument(1)));
    }

    private AvatarImages images(long maxSize) {
        return new AvatarImages(avatarRepository, detector, optimizer, clock, maxSize);
    }

    private static InputStream png(int size) {
        byte[] bytes = new byte[size];
        System.arraycopy(PNG_MAGIC, 0, bytes, 0, PNG_MAGIC.length);
        return new ByteArrayInputStream(bytes);
    }

    private static UUID idOf(String url) {
        return AvatarImages.idOf(url).orElseThrow();
    }

    @Test
    void theNameIsStrippedAndSaved() {
        User updated = new UpdateProfileService(userRepository).execute(new UpdateProfileCommand(local.getId(), "  Ada Lovelace "));

        assertThat(updated.getName()).isEqualTo("Ada Lovelace");
        assertThat(updated.getEmail()).isEqualTo("ada@example.com");
    }

    @Test
    void anUnknownUserIsNotFound() {
        assertThatThrownBy(() -> new UpdateProfileService(userRepository).execute(new UpdateProfileCommand(UUID.randomUUID(), "x")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void changingThePasswordNeedsTheCurrentOneAndEndsEverySession() {
        ChangePasswordService service = new ChangePasswordService(userRepository, passwordHasher, refreshTokenRepository, clock);

        assertThatThrownBy(() -> service.execute(new ChangePasswordCommand(local.getId(), "wrong", "new-password")))
                .isInstanceOf(WrongPasswordException.class);
        verify(userRepository, never()).save(any(User.class));
        verify(refreshTokenRepository, never()).revokeAllOfUser(any(), any());

        service.execute(new ChangePasswordCommand(local.getId(), "old-pass", "new-password"));

        assertThat(local.getPasswordHash()).isEqualTo("hash(new-password)");
        verify(refreshTokenRepository).revokeAllOfUser(local.getId(), NOW);
    }

    @Test
    void aGithubOnlyAccountHasNoPasswordToChange() {
        ChangePasswordService service = new ChangePasswordService(userRepository, passwordHasher, refreshTokenRepository, clock);

        assertThatThrownBy(() -> service.execute(new ChangePasswordCommand(github.getId(), "x", "new-password")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(github.hasPassword()).isFalse();
    }

    @Test
    void thePasswordsStayOutOfTheCommandText() {
        assertThat(new ChangePasswordCommand(local.getId(), "old-pass", "new-password").toString())
                .doesNotContain("old-pass").doesNotContain("new-password");
    }

    @Test
    void aPictureIsStoredAndReplacesThePreviousOne() {
        ChangeAvatarService service = new ChangeAvatarService(userRepository, images(1024));

        String first = service.execute(new ChangeAvatarCommand(local.getId(), png(100))).getAvatarUrl();
        String second = service.execute(new ChangeAvatarCommand(local.getId(), png(200))).getAvatarUrl();

        assertThat(first).startsWith(AvatarImages.URL_PREFIX);
        assertThat(second).startsWith(AvatarImages.URL_PREFIX).isNotEqualTo(first);
        assertThat(avatars).containsOnlyKeys(idOf(second));
        assertThat(avatars.get(idOf(second)).contentType()).isEqualTo("image/png");
        assertThat(avatars.get(idOf(second)).createdAt()).isEqualTo(NOW);
        assertThat(new GetAvatarService(avatarRepository).execute(new GetAvatarQuery(idOf(second))).content()).hasSize(200);
    }

    @Test
    void aGithubPictureIsReplacedButNotTouched() {
        String url = new ChangeAvatarService(userRepository, images(1024)).execute(new ChangeAvatarCommand(github.getId(), png(100))).getAvatarUrl();

        assertThat(url).startsWith(AvatarImages.URL_PREFIX);
        assertThat(avatars).hasSize(1);
    }

    @Test
    void thePictureIsReEncodedOnlyWhenThatMakesItSmaller() {
        optimizer = (content, contentType) -> Optional.of(new OptimizedImage(new byte[10], "image/webp"));
        String url = new ChangeAvatarService(userRepository, images(1024)).execute(new ChangeAvatarCommand(local.getId(), png(100))).getAvatarUrl();

        assertThat(avatars.get(idOf(url)).contentType()).isEqualTo("image/webp");
        assertThat(avatars.get(idOf(url)).content()).hasSize(10);
    }

    @Test
    void notAnImageOrTooLargeIsRejectedAndNothingChanges() {
        ChangeAvatarService service = new ChangeAvatarService(userRepository, images(1024));

        assertThatThrownBy(() -> service.execute(new ChangeAvatarCommand(local.getId(), new ByteArrayInputStream("GIF89a....".getBytes()))))
                .isInstanceOfSatisfying(EvidenceRejectedException.class, exception -> assertThat(exception.getReason()).isEqualTo(EvidenceRejection.UNSUPPORTED_TYPE));
        assertThatThrownBy(() -> service.execute(new ChangeAvatarCommand(local.getId(), png(2048))))
                .isInstanceOfSatisfying(EvidenceRejectedException.class, exception -> assertThat(exception.getReason()).isEqualTo(EvidenceRejection.TOO_LARGE));
        assertThat(local.getAvatarUrl()).isNull();
        assertThat(avatars).isEmpty();
    }

    @Test
    void theUploadStreamIsClosed() {
        AtomicBoolean closed = new AtomicBoolean();
        InputStream content = new ByteArrayInputStream(new byte[0]) {
            @Override
            public void close() throws IOException {
                closed.set(true);
                super.close();
            }
        };

        assertThatThrownBy(() -> new ChangeAvatarService(userRepository, images(1024)).execute(new ChangeAvatarCommand(local.getId(), content)))
                .isInstanceOf(EvidenceRejectedException.class);
        assertThat(closed).isTrue();
    }

    @Test
    void aPictureIsRemovedIfTheProfileCannotBeSaved() {
        when(userRepository.save(any(User.class))).thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> new ChangeAvatarService(userRepository, images(1024)).execute(new ChangeAvatarCommand(local.getId(), png(100))))
                .isInstanceOf(IllegalStateException.class);
        assertThat(avatars).isEmpty();
    }

    @Test
    void removingThePictureGoesBackToTheInitials() {
        String url = new ChangeAvatarService(userRepository, images(1024)).execute(new ChangeAvatarCommand(local.getId(), png(100))).getAvatarUrl();
        RemoveAvatarService service = new RemoveAvatarService(userRepository, images(1024));

        assertThat(service.execute(new RemoveAvatarCommand(local.getId())).getAvatarUrl()).isNull();
        assertThat(avatars).doesNotContainKey(idOf(url));

        service.execute(new RemoveAvatarCommand(local.getId()));
        verify(userRepository, times(2)).save(any(User.class));
    }

    @Test
    void anUnknownPictureIsNotFound() {
        assertThatThrownBy(() -> new GetAvatarService(avatarRepository).execute(new GetAvatarQuery(UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void onlyAWellFormedUrlOfOursPointsToAPicture() {
        UUID id = UUID.randomUUID();

        assertThat(AvatarImages.idOf(AvatarImages.URL_PREFIX + id)).contains(id);
        assertThat(AvatarImages.idOf(null)).isEmpty();
        assertThat(AvatarImages.idOf("https://avatars.githubusercontent.com/u/1")).isEmpty();
        assertThat(AvatarImages.idOf(AvatarImages.URL_PREFIX + "not-a-uuid")).isEmpty();
    }

    @Test
    void ownersAndAdminsChangeTheWorkspacePicture() {
        WorkspaceAccess access = new WorkspaceAccess(workspaceRepository);
        ChangeWorkspaceAvatarService change = new ChangeWorkspaceAvatarService(access, workspaceRepository, images(1024));
        RemoveWorkspaceAvatarService remove = new RemoveWorkspaceAvatarService(access, workspaceRepository, images(1024));

        String first = change.execute(new ChangeWorkspaceAvatarCommand(local.getId(), workspace.getId(), png(100))).getAvatarUrl();
        String second = change.execute(new ChangeWorkspaceAvatarCommand(adminId, workspace.getId(), png(100))).getAvatarUrl();

        assertThat(avatars).containsOnlyKeys(idOf(second));
        assertThat(first).isNotEqualTo(second);

        assertThat(remove.execute(new RemoveWorkspaceAvatarCommand(adminId, workspace.getId())).getAvatarUrl()).isNull();
        assertThat(avatars).isEmpty();
    }

    @Test
    void aMemberCannotChangeTheWorkspacePictureAndAnOutsiderDoesNotSeeIt() {
        WorkspaceAccess access = new WorkspaceAccess(workspaceRepository);
        ChangeWorkspaceAvatarService change = new ChangeWorkspaceAvatarService(access, workspaceRepository, images(1024));
        RemoveWorkspaceAvatarService remove = new RemoveWorkspaceAvatarService(access, workspaceRepository, images(1024));

        assertThatThrownBy(() -> change.execute(new ChangeWorkspaceAvatarCommand(memberId, workspace.getId(), png(100))))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> remove.execute(new RemoveWorkspaceAvatarCommand(memberId, workspace.getId())))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> change.execute(new ChangeWorkspaceAvatarCommand(UUID.randomUUID(), workspace.getId(), png(100))))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(avatars).isEmpty();
    }
}
