package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteCommentUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteCommentCommand;
import io.github.arthursouto.prumo.application.port.out.CommentRepositoryPort;
import io.github.arthursouto.prumo.domain.model.comment.Comment;

public class DeleteCommentService implements DeleteCommentUseCase {

    private final CommentAccess comments;
    private final CommentRepositoryPort commentRepository;
    private final WorkspaceEvents events;

    public DeleteCommentService(CommentAccess comments, CommentRepositoryPort commentRepository, WorkspaceEvents events) {
        this.comments = comments;
        this.commentRepository = commentRepository;
        this.events = events;
    }

    @Override
    public void execute(DeleteCommentCommand command) {
        Comment comment = comments.ownedBy(command.userId(), command.workspaceId(), command.commentId());

        commentRepository.delete(comment);
        events.batch(command.workspaceId(), Actor.user(command.userId())).commentDeleted(comment).publish();
    }
}
