package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.LinkEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.LinkEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

/** Any member can tie an evidence to a criterion, as any member can check a criterion off. */
public class LinkEvidenceService implements LinkEvidenceUseCase {

    private final EvidenceAccess evidences;
    private final StoryRepositoryPort storyRepository;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceAuthors authors;

    public LinkEvidenceService(EvidenceAccess evidences,
                               StoryRepositoryPort storyRepository,
                               EvidenceRepositoryPort evidenceRepository,
                               EvidenceAuthors authors) {
        this.evidences = evidences;
        this.storyRepository = storyRepository;
        this.evidenceRepository = evidenceRepository;
        this.authors = authors;
    }

    @Override
    public EvidenceView execute(LinkEvidenceCommand command) {
        Evidence evidence = evidences.visibleTo(command.userId(), command.workspaceId(), command.evidenceId());
        UserStory story = storyRepository.findById(evidence.getStoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Story not found"));

        EvidenceCriteria.require(story, command.criterionId());

        if (!evidence.linkTo(command.criterionId())) {
            return authors.view(evidence);
        }

        return authors.view(evidenceRepository.save(evidence));
    }
}
