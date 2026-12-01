package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.EditCommentUseCase;
import io.github.arthursouto.prumo.application.port.in.command.EditCommentCommand;
import io.github.arthursouto.prumo.application.port.in.result.CommentView;
import io.github.arthursouto.prumo.application.port.out.CommentRepositoryPort;
import io.github.arthursouto.prumo.domain.model.comment.Comment;

public class EditCommentService implements EditCommentUseCase {

    private final CommentAccess comments;
    private final CommentRepositoryPort commentRepository;
    private final CommentAuthors authors;
    private final WorkspaceEvents events;

    public EditCommentService(CommentAccess comments, CommentRepositoryPort commentRepository, CommentAuthors authors, WorkspaceEvents events) {
        this.comments = comments;
        this.commentRepository = commentRepository;
        this.authors = authors;
        this.events = events;
    }

    @Override
    public CommentView execute(EditCommentCommand command) {
        Comment comment = comments.ownedBy(command.userId(), command.workspaceId(), command.commentId());

        if (!comment.edit(command.body().strip())) {
            return authors.view(comment);
        }

        CommentView view = authors.view(commentRepository.save(comment));
        events.batch(command.workspaceId(), Actor.user(command.userId())).commentUpdated(view).publish();

        return view;
    }
}
