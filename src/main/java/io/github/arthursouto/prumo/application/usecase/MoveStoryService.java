package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.MoveStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.MoveStoryCommand;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.BoardColumn;
import io.github.arthursouto.prumo.domain.model.board.Rank;
import io.github.arthursouto.prumo.domain.model.story.ChangeSource;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MoveStoryService implements MoveStoryUseCase {

    private final WorkspaceAccess access;
    private final BoardProvisioner boards;
    private final StoryLookup stories;
    private final StoryRepositoryPort storyRepository;
    private final ActivityLog activity;
    private final WorkspaceEvents events;

    public MoveStoryService(WorkspaceAccess access,
                            BoardProvisioner boards,
                            StoryLookup stories,
                            StoryRepositoryPort storyRepository,
                            ActivityLog activity,
                            WorkspaceEvents events) {
        this.activity = activity;
        this.access = access;
        this.boards = boards;
        this.stories = stories;
        this.storyRepository = storyRepository;
        this.events = events;
    }

    @Override
    public UserStory execute(MoveStoryCommand command) {
        UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);
        Board board = boards.ensure(access.member(command.userId(), command.workspaceId()));
        board.require(command.columnId());
        UUID fromColumn = story.getColumnId();

        Actor actor = Actor.of(command.source(), command.userId());
        Placement placement = place(command, story, board);
        UserStory moved = placement.story();

        if (!fromColumn.equals(moved.getColumnId())) {
            activity.record(moved.getWorkspaceId(), moved.getId(), actor, ActivityType.STORY_MOVED,
                    board.find(fromColumn).map(BoardColumn::getName).orElse(null), board.require(moved.getColumnId()).getName());
        }

        events.batch(command.workspaceId(), actor).storyMoved(moved, fromColumn, placement.afterStoryId()).publish();

        return moved;
    }

    /** The moved story and the story right above it in the destination column (null at the top). */
    private record Placement(UserStory story, UUID afterStoryId) {
    }

    private Placement place(MoveStoryCommand command, UserStory story, Board board) {
        List<UserStory> column = storyRepository.findAllByColumnId(command.columnId()).stream()
                .filter(other -> !other.getId().equals(story.getId()))
                .toList();
        int index = insertionIndex(column, command.afterStoryId(), command.beforeStoryId());
        UUID after = index == 0 ? null : column.get(index - 1).getId();
        String lower = index == 0 ? null : column.get(index - 1).getRank();
        String upper = index == column.size() ? null : column.get(index).getRank();

        if (upper != null && lower != null && lower.compareTo(upper) >= 0) {
            return new Placement(rebalance(story, column, index, command), after);
        }

        String rank = Rank.between(lower, upper);

        if (Rank.isExhausted(rank)) {
            return new Placement(rebalance(story, column, index, command), after);
        }

        story.moveTo(command.columnId(), rank, command.source());

        return new Placement(storyRepository.save(story), after);
    }

    private static int insertionIndex(List<UserStory> column, UUID afterId, UUID beforeId) {
        if (afterId == null && beforeId == null) {
            return column.size();
        }

        if (afterId != null) {
            int after = indexOf(column, afterId);

            if (beforeId != null && indexOf(column, beforeId) != after + 1) {
                throw new BusinessRuleException("The reference stories must be neighbours in the destination column");
            }

            return after + 1;
        }

        return indexOf(column, beforeId);
    }

    private static int indexOf(List<UserStory> column, UUID storyId) {
        for (int index = 0; index < column.size(); index++) {
            if (column.get(index).getId().equals(storyId)) {
                return index;
            }
        }

        throw new BusinessRuleException("The reference story is not in the destination column");
    }

    /** Spreads the ranks again; only the moved story takes the source, the others just get a new rank. */
    private UserStory rebalance(UserStory story, List<UserStory> column, int index, MoveStoryCommand command) {
        List<UserStory> ordered = new ArrayList<>(column);
        ordered.add(index, story);
        List<String> ranks = Rank.spread(ordered.size());

        for (int position = 0; position < ordered.size(); position++) {
            UserStory item = ordered.get(position);
            ChangeSource source = item == story ? command.source() : item.getColumnSource();

            item.moveTo(command.columnId(), ranks.get(position), source);
        }

        storyRepository.saveAll(ordered);

        return story;
    }
}
