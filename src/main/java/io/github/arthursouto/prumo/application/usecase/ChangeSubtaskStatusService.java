package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ChangeSubtaskStatusUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangeSubtaskStatusCommand;
import io.github.arthursouto.prumo.application.port.in.result.SubtaskView;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

public class ChangeSubtaskStatusService implements ChangeSubtaskStatusUseCase {

    private final SubtaskLookup lookup;
    private final BoardProvisioner boards;
    private final SubtaskWorkflow workflow;
    private final WorkspaceEvents events;

    public ChangeSubtaskStatusService(SubtaskLookup lookup, BoardProvisioner boards, SubtaskWorkflow workflow, WorkspaceEvents events) {
        this.lookup = lookup;
        this.boards = boards;
        this.workflow = workflow;
        this.events = events;
    }

    @Override
    public SubtaskView execute(ChangeSubtaskStatusCommand command) {
        Subtask subtask = lookup.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);
        Board board = boards.ensure(lookup.workspace(command.userId(), command.workspaceId(), Permission.EDIT_STORIES));

        Actor actor = Actor.of(command.source(), command.userId());
        WorkspaceEvents.Batch batch = events.batch(command.workspaceId(), actor);
        SubtaskView view = lookup.view(workflow.changeStatus(board, subtask, command.status(), actor, batch));
        batch.publish();

        return view;
    }
}
