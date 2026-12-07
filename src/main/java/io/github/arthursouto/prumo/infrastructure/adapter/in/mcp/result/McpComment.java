package io.github.arthursouto.prumo.infrastructure.adapter.in.mcp.result;

import io.github.arthursouto.prumo.application.port.in.result.CommentView;
import io.github.arthursouto.prumo.domain.model.comment.Comment;

import java.time.Instant;
import java.util.UUID;

/** A comment that was just added; {@code subtaskKey} is null when it is on the story. */
public record McpComment(UUID id, String subtaskKey, String body, Instant createdAt) {

    public static McpComment from(CommentView view) {
        Comment comment = view.comment();

        return new McpComment(comment.getId(), comment.getSubtaskKey(), comment.getBody(), comment.getCreatedAt());
    }
}
