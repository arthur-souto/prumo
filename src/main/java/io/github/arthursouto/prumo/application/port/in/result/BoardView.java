package io.github.arthursouto.prumo.application.port.in.result;

import io.github.arthursouto.prumo.application.port.out.realtime.EventPosition;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.story.SubtaskProgress;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The board with its stories. {@code sync} is the live board's position read before the stories: every event past it
 * may or may not be reflected in them, so a client applies the events after it (applying one twice is harmless).
 */
public record BoardView(Board board, List<UserStory> stories, Map<UUID, SubtaskProgress> subtaskProgress, EventPosition sync) {

    public BoardView(Board board, List<UserStory> stories) {
        this(board, stories, Map.of(), null);
    }
}
