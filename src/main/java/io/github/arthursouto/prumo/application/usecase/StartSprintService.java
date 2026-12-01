package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.StartSprintUseCase;
import io.github.arthursouto.prumo.application.port.in.command.SprintCommand;
import io.github.arthursouto.prumo.application.port.in.result.SprintView;
import io.github.arthursouto.prumo.application.port.out.SprintRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.realtime.BoardPayloads;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.model.sprint.Sprint;

import java.util.List;

public class StartSprintService implements StartSprintUseCase {

    private final SprintLookup sprints;
    private final SprintRepositoryPort sprintRepository;
    private final StoryRepositoryPort storyRepository;
    private final SprintViews views;
    private final SprintSnapshots snapshots;
    private final WorkspaceEvents events;

    public StartSprintService(SprintLookup sprints,
                              SprintRepositoryPort sprintRepository,
                              StoryRepositoryPort storyRepository,
                              SprintViews views,
                              SprintSnapshots snapshots,
                              WorkspaceEvents events) {
        this.sprints = sprints;
        this.sprintRepository = sprintRepository;
        this.storyRepository = storyRepository;
        this.views = views;
        this.snapshots = snapshots;
        this.events = events;
    }

    @Override
    public SprintView execute(SprintCommand command) {
        Sprint sprint = sprints.asEditor(command.userId(), command.workspaceId(), command.sprintId());

        if (!sprint.isPlanned()) {
            throw new BusinessRuleException("Only a planned sprint can be started");
        }

        if (sprintRepository.findActive(command.workspaceId()).isPresent()) {
            throw new ConflictException("Another sprint is already active");
        }

        sprint.start(SprintViews.points(storyRepository.findAllBySprintIds(List.of(sprint.getId()))));

        Sprint started = sprintRepository.save(sprint);
        snapshots.record(started);

        SprintView view = views.of(started);
        events.batch(command.workspaceId(), Actor.user(command.userId())).boardChanged(BoardPayloads.SPRINT).publish();

        return view;
    }
}
