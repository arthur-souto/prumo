package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ChangeMemberRoleUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangeMemberRoleCommand;
import io.github.arthursouto.prumo.application.port.in.result.MemberView;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.RoleChange;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

public class ChangeMemberRoleService implements ChangeMemberRoleUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final UserRepositoryPort userRepository;

    public ChangeMemberRoleService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, UserRepositoryPort userRepository) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
    }

    @Override
    public MemberView execute(ChangeMemberRoleCommand command) {
        Workspace workspace = access.require(command.userId(), command.workspaceId(), Permission.MANAGE_MEMBERS);
        RoleChange change = workspace.changeRole(command.userId(), command.memberId(), command.role());

        if (change.changed()) {
            WorkspaceActivity history = WorkspaceActivity.roleChanged(workspace.getId(), command.userId(), change);

            // the person left between reading the workspace and writing the role: nothing was changed nor recorded
            if (!workspaceRepository.changeRole(workspace.getId(), change.userId(), change.to(), history)) {
                throw new ResourceNotFoundException("Member not found");
            }
        }

        WorkspaceMember member = workspace.getMembers().stream()
                .filter(candidate -> candidate.getUserId().equals(change.userId()))
                .findFirst()
                .orElseThrow();
        User user = userRepository.findById(member.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Member not found"));

        return new MemberView(user.getId(), user.getName(), user.getAvatarUrl(), member.getRole(), user.getEmail(), member.getCreatedAt());
    }
}
