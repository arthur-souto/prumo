package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Puts the author's name and picture on evidences, looking each author up once, and whether the viewer can remove each one. */
public class EvidenceAuthors {

    private final UserRepositoryPort userRepository;
    private final WorkspaceAccess access;
    private final EvidenceSubtasks subtasks;

    public EvidenceAuthors(UserRepositoryPort userRepository, WorkspaceAccess access, EvidenceSubtasks subtasks) {
        this.userRepository = userRepository;
        this.access = access;
        this.subtasks = subtasks;
    }

    public EvidenceView view(UUID viewerId, Evidence evidence) {
        return views(viewerId, evidence.getWorkspaceId(), List.of(evidence)).get(0);
    }

    public List<EvidenceView> views(UUID viewerId, UUID workspaceId, List<Evidence> evidences) {
        Workspace workspace = access.member(viewerId, workspaceId);
        boolean edits = workspace.can(viewerId, Permission.EDIT_STORIES);
        boolean manages = edits && workspace.can(viewerId, Permission.MANAGE_WORKSPACE);
        Map<UUID, Optional<User>> authors = new HashMap<>();
        Map<UUID, String> subtaskKeys = subtasks.keys(evidences);

        return evidences.stream()
                .map(evidence -> {
                    Optional<User> author = evidence.getAuthorId() == null
                            ? Optional.empty()
                            : authors.computeIfAbsent(evidence.getAuthorId(), userRepository::findById);

                    return new EvidenceView(evidence, author.map(User::getName).orElse(null), author.map(User::getAvatarUrl).orElse(null),
                            manages || edits && evidence.isUploadedBy(viewerId),
                            evidence.getSubtaskId() == null ? null : subtaskKeys.get(evidence.getSubtaskId()));
                })
                .toList();
    }
}
