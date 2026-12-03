package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.application.port.in.ListEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ListEvidencesQuery;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.util.List;

public class ListEvidencesService implements ListEvidencesUseCase {

    private final StoryLookup stories;
    private final SubtaskLookup subtasks;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceAuthors authors;

    public ListEvidencesService(StoryLookup stories, SubtaskLookup subtasks, EvidenceRepositoryPort evidenceRepository, EvidenceAuthors authors) {
        this.stories = stories;
        this.subtasks = subtasks;
        this.evidenceRepository = evidenceRepository;
        this.authors = authors;
    }

    @Override
    public List<EvidenceView> execute(ListEvidencesQuery query) {
        if (query.subtaskKey() != null) {
            Subtask subtask = subtasks.asMember(query.userId(), query.workspaceId(), query.subtaskKey());

            return authors.views(query.userId(), query.workspaceId(), evidenceRepository.findOfSubtask(subtask.getId()));
        }

        UserStory story = stories.asMember(query.userId(), query.workspaceId(), query.storyKey());

        return authors.views(query.userId(), query.workspaceId(), evidenceRepository.findOfStory(story.getId()));
    }
}
