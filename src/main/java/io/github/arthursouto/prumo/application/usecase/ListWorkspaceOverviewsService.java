package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ListWorkspaceOverviewsUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceOverviewsQuery;
import io.github.arthursouto.prumo.application.port.in.result.MemberFace;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceOverview;
import io.github.arthursouto.prumo.application.port.out.BoardRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public class ListWorkspaceOverviewsService implements ListWorkspaceOverviewsUseCase {

    private final WorkspaceRepositoryPort workspaceRepository;
    private final BoardRepositoryPort boardRepository;
    private final StoryRepositoryPort storyRepository;
    private final UserRepositoryPort userRepository;

    public ListWorkspaceOverviewsService(WorkspaceRepositoryPort workspaceRepository,
                                         BoardRepositoryPort boardRepository,
                                         StoryRepositoryPort storyRepository,
                                         UserRepositoryPort userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.boardRepository = boardRepository;
        this.storyRepository = storyRepository;
        this.userRepository = userRepository;
    }

    @Override
    public List<WorkspaceOverview> execute(ListWorkspaceOverviewsQuery query) {
        List<Workspace> workspaces = workspaceRepository.findAllByMemberUserId(query.userId());

        if (workspaces.isEmpty()) {
            return List.of();
        }

        List<UUID> workspaceIds = workspaces.stream().map(Workspace::getId).toList();
        Map<UUID, Board> boards = boardRepository.findAllByWorkspaceIds(workspaceIds).stream()
                .collect(Collectors.toMap(Board::getWorkspaceId, Function.identity()));
        Map<UUID, Long> storiesByColumn = storyRepository.countByColumn(workspaceIds);
        Set<UUID> userIds = workspaces.stream()
                .flatMap(workspace -> workspace.getMembers().stream())
                .map(WorkspaceMember::getUserId)
                .collect(Collectors.toSet());
        Map<UUID, User> users = userRepository.findAllByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return workspaces.stream()
                .map(workspace -> overview(workspace, boards.get(workspace.getId()), storiesByColumn, users))
                .toList();
    }

    private static WorkspaceOverview overview(Workspace workspace, Board board, Map<UUID, Long> storiesByColumn, Map<UUID, User> users) {
        List<MemberFace> members = workspace.getMembers().stream()
                .map(member -> users.get(member.getUserId()))
                .filter(Objects::nonNull)
                .map(user -> new MemberFace(user.getId(), user.getName(), user.getAvatarUrl()))
                .toList();

        if (board == null) {
            return new WorkspaceOverview(workspace, 0, 0, members);
        }

        long total = board.getColumns().stream()
                .mapToLong(column -> storiesByColumn.getOrDefault(column.getId(), 0L))
                .sum();

        return new WorkspaceOverview(workspace, total, storiesByColumn.getOrDefault(board.doneColumn().getId(), 0L), members);
    }
}
