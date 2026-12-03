package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.command.ListWorkspaceOverviewsQuery;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceOverview;
import io.github.arthursouto.prumo.application.port.out.BoardRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.BoardColumn;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ListWorkspaceOverviewsServiceTest {

    @Mock
    private WorkspaceRepositoryPort workspaceRepository;

    @Mock
    private BoardRepositoryPort boardRepository;

    @Mock
    private StoryRepositoryPort storyRepository;

    @Mock
    private UserRepositoryPort userRepository;

    @InjectMocks
    private ListWorkspaceOverviewsService service;

    private final UUID userId = UUID.randomUUID();

    private User user(UUID id, String name) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.getName()).thenReturn(name);
        return user;
    }

    @Test
    void summarisesEveryWorkspaceWithOneReadOfEachKind() {
        Workspace first = Workspace.create("Acme", "acme", null, userId);
        Workspace second = Workspace.create("Beta", "beta", null, userId);
        Board board = Board.withDefaults(first.getId(), "ACM");
        UUID todo = board.ofKind(ColumnKind.TODO).orElseThrow().getId();
        UUID done = board.ofKind(ColumnKind.DONE).orElseThrow().getId();
        List<UUID> ids = List.of(first.getId(), second.getId());
        User ana = user(userId, "Ana");
        when(workspaceRepository.findAllByMemberUserId(userId)).thenReturn(List.of(first, second));
        when(boardRepository.findAllByWorkspaceIds(ids)).thenReturn(List.of(board));
        when(storyRepository.countByColumn(ids)).thenReturn(Map.of(todo, 1L, done, 3L));
        when(userRepository.findAllByIds(Set.of(userId))).thenReturn(List.of(ana));

        List<WorkspaceOverview> overviews = service.execute(new ListWorkspaceOverviewsQuery(userId));

        assertThat(overviews).extracting(WorkspaceOverview::workspace).containsExactly(first, second);
        assertThat(overviews).extracting(WorkspaceOverview::totalStories).containsExactly(4L, 0L);
        assertThat(overviews).extracting(WorkspaceOverview::doneStories).containsExactly(3L, 0L);
        assertThat(overviews.get(1).members()).extracting(face -> face.name()).containsExactly("Ana");
    }

    @Test
    void countsTheLastColumnWhenTheBoardHasNoDoneColumn() {
        Workspace workspace = Workspace.create("Acme", "acme", null, userId);
        BoardColumn todo = BoardColumn.create(workspace.getId(), "To Do", ColumnKind.TODO, 0);
        BoardColumn shipped = BoardColumn.create(workspace.getId(), "Shipped", ColumnKind.CUSTOM, 1);
        List<UUID> ids = List.of(workspace.getId());
        when(workspaceRepository.findAllByMemberUserId(userId)).thenReturn(List.of(workspace));
        when(boardRepository.findAllByWorkspaceIds(ids)).thenReturn(List.of(Board.of(workspace.getId(), "ACM", false, List.of(shipped, todo))));
        when(storyRepository.countByColumn(ids)).thenReturn(Map.of(todo.getId(), 1L, shipped.getId(), 2L));

        WorkspaceOverview overview = service.execute(new ListWorkspaceOverviewsQuery(userId)).get(0);

        assertThat(overview.totalStories()).isEqualTo(3);
        assertThat(overview.doneStories()).isEqualTo(2);
    }

    @Test
    void readsNothingElseWhenTheUserHasNoWorkspace() {
        when(workspaceRepository.findAllByMemberUserId(userId)).thenReturn(List.of());

        assertThat(service.execute(new ListWorkspaceOverviewsQuery(userId))).isEmpty();
        verifyNoInteractions(boardRepository, storyRepository, userRepository);
    }
}
