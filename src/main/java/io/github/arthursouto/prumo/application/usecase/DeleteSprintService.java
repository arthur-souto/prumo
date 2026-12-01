package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteSprintUseCase;
import io.github.arthursouto.prumo.application.port.in.command.SprintCommand;
import io.github.arthursouto.prumo.application.port.out.SprintRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.model.sprint.Sprint;

public class DeleteSprintService implements DeleteSprintUseCase {

    private final SprintLookup sprints;
    private final SprintRepositoryPort sprintRepository;
    private final WorkspaceEvents events;

    public DeleteSprintService(SprintLookup sprints, SprintRepositoryPort sprintRepository, WorkspaceEvents events) {
        this.sprints = sprints;
        this.sprintRepository = sprintRepository;
        this.events = events;
    }

    @Override
    public void execute(SprintCommand command) {
        Sprint sprint = sprints.asEditor(command.userId(), command.workspaceId(), command.sprintId());

        if (!sprint.isPlanned()) {
            throw new BusinessRuleException("Only a planned sprint can be deleted");
        }

        sprintRepository.delete(sprint);
        // its stories go back to the backlog (the database clears their sprint), so the board reloads
        events.batch(command.workspaceId(), Actor.user(command.userId())).boardChanged(BoardPayloads.SPRINT).publish();
    }
}
