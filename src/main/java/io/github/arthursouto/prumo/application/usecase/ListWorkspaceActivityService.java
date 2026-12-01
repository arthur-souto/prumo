package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ListWorkspaceActivityUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceActivityQuery;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceActivityView;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceActivityRepositoryPort;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ListWorkspaceActivityService implements ListWorkspaceActivityUseCase {

    static final int LIMIT = 100;

    private final WorkspaceAccess access;
    private final WorkspaceActivityRepositoryPort activityRepository;
    private final UserRepositoryPort userRepository;

    public ListWorkspaceActivityService(WorkspaceAccess access, WorkspaceActivityRepositoryPort activityRepository, UserRepositoryPort userRepository) {
        this.access = access;
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
    }

    @Override
    public List<WorkspaceActivityView> execute(ListWorkspaceActivityQuery query) {
        Workspace workspace = access.require(query.userId(), query.workspaceId(), Permission.MANAGE_MEMBERS);
        Map<UUID, Optional<User>> users = new HashMap<>();

        return activityRepository.findByWorkspaceId(workspace.getId(), LIMIT).stream()
                .map(entry -> new WorkspaceActivityView(
                        entry,
                        user(users, entry.actorId()).map(User::getName).orElse(null),
                        user(users, entry.actorId()).map(User::getAvatarUrl).orElse(null),
                        user(users, entry.targetUserId()).map(User::getName).orElse(null)))
                .toList();
    }

    private Optional<User> user(Map<UUID, Optional<User>> cache, UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }

        return cache.computeIfAbsent(userId, userRepository::findById);
    }
}
