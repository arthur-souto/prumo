package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.BoardColumn;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Schema(description = "The Kanban board of a workspace. Stories come ordered by rank inside each column")
public record BoardResponse(
        String keyPrefix,
        boolean automationEnabled,
        boolean consolidateStories,
        List<ColumnResponse> columns,
        List<StoryResponse> stories,
        @Schema(description = "Where the live board stood when the stories were read; null in responses that are not the full board")
        SyncResponse sync
) {

    public static BoardResponse from(Board board, List<UserStory> stories) {
        return from(board, stories, Map.of());
    }

    public static BoardResponse from(Board board, List<UserStory> stories, Map<UUID, SubtaskProgress> progress) {
        return from(board, stories, progress, null);
    }

    public static BoardResponse from(Board board, List<UserStory> stories, Map<UUID, SubtaskProgress> progress, EventPosition sync) {
        return new BoardResponse(
                board.getKeyPrefix(),
                board.isAutomationEnabled(),
                board.isConsolidateStories(),
                board.getColumns().stream().map(ColumnResponse::from).toList(),
                stories.stream().map(story -> StoryResponse.from(story, progress.get(story.getId()))).toList(),
                sync == null ? null : new SyncResponse(sync.epoch(), sync.version())
        );
    }

    @Schema(description = "Position of the live board's event log. Apply the real-time events of this epoch with a greater version; "
            + "a different epoch means the server restarted and the board must be reloaded")
    public record SyncResponse(
            @Schema(description = "Names the event log; changes when the server restarts") String epoch,
            @Schema(description = "Version of the last event published before the stories were read") long version) {
    }

    public record ColumnResponse(UUID id, String name, ColumnKind kind, int position) {

        public static ColumnResponse from(BoardColumn column) {
            return new ColumnResponse(column.getId(), column.getName(), column.getKind(), column.getPosition());
        }
    }
}
