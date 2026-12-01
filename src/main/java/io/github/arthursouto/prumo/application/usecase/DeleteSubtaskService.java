package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteSubtaskUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteSubtaskCommand;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

public class DeleteSubtaskService implements DeleteSubtaskUseCase {

    private final SubtaskLookup lookup;
    private final SubtaskRepositoryPort subtaskRepository;
    private final WorkspaceEvents events;

    public DeleteSubtaskService(SubtaskLookup lookup, SubtaskRepositoryPort subtaskRepository, WorkspaceEvents events) {
        this.lookup = lookup;
        this.subtaskRepository = subtaskRepository;
        this.events = events;
    }

    @Override
    public void execute(DeleteSubtaskCommand command) {
        Subtask subtask = lookup.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);

        subtaskRepository.deleteById(subtask.getId());
        events.batch(command.workspaceId(), Actor.user(command.userId())).subtaskDeleted(subtask).publish();
    }
}
