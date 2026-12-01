package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteStoryUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteStoryCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.util.List;

/** The database drops the story's evidence records with it; their files are removed here, after the story is gone. */
public class DeleteStoryService implements DeleteStoryUseCase {

    private final StoryLookup stories;
    private final StoryRepositoryPort storyRepository;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final WorkspaceEvents events;

    public DeleteStoryService(StoryLookup stories,
                              StoryRepositoryPort storyRepository,
                              EvidenceRepositoryPort evidenceRepository,
                              EvidenceStoragePort storage,
                              WorkspaceEvents events) {
        this.stories = stories;
        this.storyRepository = storyRepository;
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.events = events;
    }

    @Override
    public void execute(DeleteStoryCommand command) {
        UserStory story = stories.require(command.userId(), command.workspaceId(), command.key(), Permission.DELETE_STORIES);
        List<Evidence> evidences = evidenceRepository.findOfStory(story.getId());

        storyRepository.deleteById(story.getId());
        evidences.forEach(evidence -> storage.delete(evidence.getStorageKey()));
        events.batch(command.workspaceId(), Actor.user(command.userId())).storyDeleted(story).publish();
    }
}
