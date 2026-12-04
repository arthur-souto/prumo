package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;


import io.github.arthursouto.prumo.application.port.in.result.BoardView;
import io.github.arthursouto.prumo.domain.model.board.BoardColumn;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record McpBoard(
        String keyPrefix,
        List<Column> columns
) {

    public record Column(
            UUID id,
            String name,
            String kind,
            List<McpStorySummary> stories
    ) {
    }

    public static McpBoard from(BoardView view) {
        List<Column> columns = view.board().getColumns().stream()
                .sorted(Comparator.comparingInt(BoardColumn::getPosition))
                .map(column -> new Column(
                        column.getId(),
                        column.getName(),
                        column.getKind().name(),
                        view.stories().stream()
                                .filter(story -> column.getId().equals(story.getColumnId()))
                                .sorted(Comparator.comparing(UserStory::getRank))
                                .map(McpStorySummary::from)
                                .toList()))
                .toList();

        return new McpBoard(view.board().getKeyPrefix(), columns);
    }
}

