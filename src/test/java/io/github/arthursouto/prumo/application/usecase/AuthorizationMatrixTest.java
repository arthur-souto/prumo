package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Every use case that acts inside a workspace, called by each role, with the real {@link WorkspaceAccess} and lookups
 * and every port mocked. A role without the use case's permission must get {@link PermissionDeniedException} (and,
 * since the check comes first, before any resource is looked up); a role with it must never get it, whatever else the
 * mocks make it fail with. The services and their commands are built by reflection, so a new constructor argument or
 * command field does not need this test to change, only a new use case does.
 */
class AuthorizationMatrixTest {

    /** Each workspace use case and the permission it requires; the audit lives in docs/permissoes.md. */
    private static final Map<String, Permission> USE_CASES = Map.ofEntries(
            Map.entry("GetWorkspaceService", Permission.VIEW),
            Map.entry("ListWorkspaceMembersService", Permission.VIEW),
            Map.entry("GetBoardService", Permission.VIEW),
            Map.entry("GetStoryService", Permission.VIEW),
            Map.entry("ListStoriesService", Permission.VIEW),
            Map.entry("ListActivityService", Permission.VIEW),
            Map.entry("ListCommentsService", Permission.VIEW),
            Map.entry("ListEvidencesService", Permission.VIEW),
            Map.entry("GetEvidenceService", Permission.VIEW),
            Map.entry("GetEvidenceContentService", Permission.VIEW),
            Map.entry("GetSubtaskService", Permission.VIEW),
            Map.entry("ListSubtasksService", Permission.VIEW),
            Map.entry("SuggestSubtaskBranchService", Permission.VIEW),
            Map.entry("ListSprintsService", Permission.VIEW),
            Map.entry("GetSprintService", Permission.VIEW),
            Map.entry("GetSprintMetricsService", Permission.VIEW),
            Map.entry("GetVelocityService", Permission.VIEW),
            Map.entry("ListConnectedRepositoriesService", Permission.VIEW),
            Map.entry("LeaveWorkspaceService", Permission.VIEW),
            Map.entry("OpenRealtimeChannelService", Permission.VIEW),
            Map.entry("SendPresenceHeartbeatService", Permission.VIEW),

            Map.entry("AddCommentService", Permission.COMMENT),
            Map.entry("EditCommentService", Permission.COMMENT),
            Map.entry("DeleteCommentService", Permission.COMMENT),

            Map.entry("CreateStoryService", Permission.EDIT_STORIES),
            Map.entry("UpdateStoryService", Permission.EDIT_STORIES),
            Map.entry("RenameStoryService", Permission.EDIT_STORIES),
            Map.entry("MoveStoryService", Permission.EDIT_STORIES),
            Map.entry("AssignStoryService", Permission.EDIT_STORIES),
            Map.entry("SetChecklistItemDoneService", Permission.EDIT_STORIES),
            Map.entry("CreateSubtaskService", Permission.EDIT_STORIES),
            Map.entry("UpdateSubtaskService", Permission.EDIT_STORIES),
            Map.entry("ChangeSubtaskStatusService", Permission.EDIT_STORIES),
            Map.entry("DeleteSubtaskService", Permission.EDIT_STORIES),
            Map.entry("CreateSubtaskBranchService", Permission.EDIT_STORIES),
            Map.entry("UploadEvidenceService", Permission.EDIT_STORIES),
            Map.entry("LinkEvidenceService", Permission.EDIT_STORIES),
            Map.entry("DeleteEvidenceService", Permission.EDIT_STORIES),
            Map.entry("PlanStoryService", Permission.EDIT_STORIES),
            Map.entry("LinkStoryRepositoryService", Permission.EDIT_STORIES),
            Map.entry("SyncWorkspacePullRequestsService", Permission.EDIT_STORIES),

            Map.entry("DeleteStoryService", Permission.DELETE_STORIES),

            Map.entry("UpdateWorkspaceService", Permission.MANAGE_WORKSPACE),
            Map.entry("ChangeWorkspaceAvatarService", Permission.MANAGE_WORKSPACE),
            Map.entry("RemoveWorkspaceAvatarService", Permission.MANAGE_WORKSPACE),
            Map.entry("UpdateBoardSettingsService", Permission.MANAGE_WORKSPACE),
            Map.entry("CreateColumnService", Permission.MANAGE_WORKSPACE),
            Map.entry("RenameColumnService", Permission.MANAGE_WORKSPACE),
            Map.entry("ReorderColumnsService", Permission.MANAGE_WORKSPACE),
            Map.entry("DeleteColumnService", Permission.MANAGE_WORKSPACE),
            Map.entry("CreateSprintService", Permission.MANAGE_WORKSPACE),
            Map.entry("UpdateSprintService", Permission.MANAGE_WORKSPACE),
            Map.entry("StartSprintService", Permission.MANAGE_WORKSPACE),
            Map.entry("CloseSprintService", Permission.MANAGE_WORKSPACE),
            Map.entry("DeleteSprintService", Permission.MANAGE_WORKSPACE),
            Map.entry("ConnectRepositoryService", Permission.MANAGE_WORKSPACE),
            Map.entry("DisconnectRepositoryService", Permission.MANAGE_WORKSPACE),
            Map.entry("TakeOverRepositoryService", Permission.MANAGE_WORKSPACE),
            Map.entry("CreateStoryRepositoryService", Permission.MANAGE_WORKSPACE),

            Map.entry("CreateInviteService", Permission.MANAGE_MEMBERS),
            Map.entry("ListInvitesService", Permission.MANAGE_MEMBERS),
            Map.entry("ReissueInviteService", Permission.MANAGE_MEMBERS),
            Map.entry("RevokeInviteService", Permission.MANAGE_MEMBERS),
            Map.entry("RemoveWorkspaceMemberService", Permission.MANAGE_MEMBERS),
            Map.entry("ChangeMemberRoleService", Permission.MANAGE_MEMBERS),
            Map.entry("ListWorkspaceActivityService", Permission.MANAGE_MEMBERS),

            Map.entry("DeleteWorkspaceService", Permission.DELETE_WORKSPACE)
    );

    private final Map<WorkspaceRole, UUID> people = new EnumMap<>(WorkspaceRole.class);
    private final Map<Class<?>, Object> built = new HashMap<>();
    private UUID other;
    private Workspace workspace;

    static Stream<Arguments> cases() {
        return USE_CASES.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .flatMap(entry -> Arrays.stream(WorkspaceRole.values()).map(role -> Arguments.of(entry.getKey(), entry.getValue(), role)));
    }

    @BeforeEach
    void setUp() {
        people.put(WorkspaceRole.OWNER, UUID.randomUUID());
        workspace = Workspace.create("Acme", "acme", null, people.get(WorkspaceRole.OWNER));
        for (WorkspaceRole role : List.of(WorkspaceRole.ADMIN, WorkspaceRole.MEMBER, WorkspaceRole.VIEWER)) {
            people.put(role, UUID.randomUUID());
            workspace.addMember(people.get(role), role, Instant.now());
        }
        other = UUID.randomUUID();
        workspace.addMember(other, WorkspaceRole.MEMBER, Instant.now());

        WorkspaceRepositoryPort workspaces = mock(WorkspaceRepositoryPort.class);
        when(workspaces.findById(workspace.getId())).thenReturn(Optional.of(workspace));
        built.put(WorkspaceRepositoryPort.class, workspaces);
        built.put(WorkspaceAccess.class, new WorkspaceAccess(workspaces));
    }

    @ParameterizedTest(name = "{0} as {2} (needs {1})")
    @MethodSource("cases")
    void aRoleGetsThroughOnlyWithThePermission(String service, Permission permission, WorkspaceRole role) throws Exception {
        Object useCase = build(Class.forName(getClass().getPackageName() + "." + service));
        Method execute = Arrays.stream(useCase.getClass().getMethods())
                .filter(method -> method.getName().equals("execute") && method.getParameterCount() == 1 && !method.isBridge())
                .findFirst()
                .orElseThrow();
        Object command = command(execute.getParameterTypes()[0], people.get(role));

        Throwable thrown = null;
        try {
            execute.invoke(useCase, command);
        } catch (InvocationTargetException exception) {
            thrown = exception.getCause();
        }

        if (role.grants(permission)) {
            assertThat(thrown instanceof PermissionDeniedException).as("%s as %s was refused: %s", service, role, thrown).isFalse();
        } else {
            assertThat(thrown).as("%s as %s", service, role).isInstanceOf(PermissionDeniedException.class);
        }
    }

    @Test
    void everyUseCaseThatChecksWorkspaceAccessIsInTheMatrix() throws Exception {
        Path folder = Path.of(WorkspaceAccess.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .resolve(getClass().getPackageName().replace('.', '/'));
        List<String> guarded;
        try (Stream<Path> files = Files.list(folder)) {
            guarded = files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith("Service.class"))
                    .map(name -> name.substring(0, name.length() - ".class".length()))
                    .filter(name -> dependsOnAccess(load(name)))
                    .sorted()
                    .toList();
        }

        // GetWorkspace loads the workspace itself, so it is listed by hand. CreateWorkspace has no workspace to hold a
        // permission in: it only asks the guard whether the caller may write
        assertThat(USE_CASES.keySet()).containsAll(guarded.stream().filter(name -> !name.equals("CreateWorkspaceService")).toList());
    }

    private Class<?> load(String simpleName) {
        try {
            return Class.forName(getClass().getPackageName() + "." + simpleName);
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private boolean dependsOnAccess(Class<?> type) {
        return Arrays.stream(type.getConstructors())
                .flatMap(constructor -> Arrays.stream(constructor.getParameterTypes()))
                .anyMatch(parameter -> parameter == WorkspaceAccess.class
                        || parameter != type && parameter.getPackageName().equals(getClass().getPackageName()) && !parameter.isInterface()
                        && dependsOnAccess(parameter));
    }

    private Object build(Class<?> type) throws Exception {
        if (built.containsKey(type)) {
            return built.get(type);
        }

        Object value;
        if (type.getPackageName().equals(getClass().getPackageName()) && !type.isInterface() && !Modifier.isAbstract(type.getModifiers())) {
            Constructor<?> constructor = Arrays.stream(type.getConstructors())
                    .max(Comparator.comparingInt(Constructor::getParameterCount))
                    .orElseThrow();
            Object[] arguments = new Object[constructor.getParameterCount()];
            for (int index = 0; index < arguments.length; index++) {
                arguments[index] = build(constructor.getParameterTypes()[index]);
            }
            value = constructor.newInstance(arguments);
        } else {
            value = simple(type).orElseGet(() -> mock(type));
        }

        built.put(type, value);
        return value;
    }

    private static Optional<Object> simple(Class<?> type) {
        if (type == int.class || type == Integer.class) return Optional.of(1);
        if (type == long.class || type == Long.class) return Optional.of(1L);
        if (type == boolean.class || type == Boolean.class) return Optional.of(false);
        if (type == String.class) return Optional.of("PRU-1");
        if (type == Duration.class) return Optional.of(Duration.ofDays(7));
        if (type == Clock.class) return Optional.of(Clock.systemUTC());
        if (type == ZoneId.class) return Optional.of(ZoneOffset.UTC);
        if (type == UUID.class) return Optional.of(UUID.randomUUID());
        if (type == LocalDate.class) return Optional.of(LocalDate.now());
        if (type == Instant.class) return Optional.of(Instant.now());
        if (type == byte[].class) return Optional.of(new byte[]{1});
        if (type == InputStream.class) return Optional.of(new ByteArrayInputStream(new byte[]{1}));
        if (type == List.class) return Optional.of(List.of());
        if (type == Set.class) return Optional.of(Set.of());
        if (type == Map.class) return Optional.of(Map.of());
        if (type == Optional.class) return Optional.of(Optional.empty());
        if (type.isEnum()) return Optional.of(type.getEnumConstants()[0]);
        return Optional.empty();
    }

    private Object command(Class<?> type, UUID actor) throws Exception {
        RecordComponent[] components = type.getRecordComponents();
        Object[] values = new Object[components.length];
        for (int index = 0; index < components.length; index++) {
            RecordComponent component = components[index];
            values[index] = switch (component.getName()) {
                case "userId" -> actor;
                case "workspaceId" -> workspace.getId();
                case "memberId" -> other;
                default -> simple(component.getType()).orElse(null);
            };
        }
        Constructor<?> canonical = type.getDeclaredConstructor(Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new));
        return canonical.newInstance(values);
    }
}
