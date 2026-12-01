package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.UpdateSubtaskUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UpdateSubtaskCommand;
import io.github.arthursouto.prumo.application.port.in.result.SubtaskView;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class UpdateSubtaskService implements UpdateSubtaskUseCase {

    private final SubtaskLookup lookup;
    private final SubtaskRepositoryPort subtaskRepository;
    private final WorkspaceEvents events;

    public UpdateSubtaskService(SubtaskLookup lookup, SubtaskRepositoryPort subtaskRepository, WorkspaceEvents events) {
        this.lookup = lookup;
        this.subtaskRepository = subtaskRepository;
        this.events = events;
    }

    @Override
    public SubtaskView execute(UpdateSubtaskCommand command) {
        Subtask subtask = lookup.require(command.userId(), command.workspaceId(), command.key(), Permission.EDIT_STORIES);

        String title = subtask.getTitle();
        String description = subtask.getDescription();

        subtask.update(command.title().strip(), Checklists.text(command.description()));

        Subtask saved = subtaskRepository.save(subtask);
        SubtaskView view = lookup.view(saved);
        List<String> changed = new ArrayList<>();
        if (!Objects.equals(title, saved.getTitle())) {
            changed.add("title");
        }
        if (!Objects.equals(description, saved.getDescription())) {
            changed.add("description");
        }
        events.batch(command.workspaceId(), Actor.user(command.userId())).subtaskUpdated(saved, changed).publish();

        return view;
    }
}
