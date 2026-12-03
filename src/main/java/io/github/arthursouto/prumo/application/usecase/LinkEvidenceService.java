package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.LinkEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.LinkEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.activity.ActivityType;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

/** Any member can tie an evidence to a criterion, as any member can check a criterion off. */
public class LinkEvidenceService implements LinkEvidenceUseCase {

    private final EvidenceAccess evidences;
    private final StoryRepositoryPort storyRepository;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceAuthors authors;
    private final ActivityLog activity;
    private final EvidenceSubtasks subtasks;

    public LinkEvidenceService(EvidenceAccess evidences,
                               StoryRepositoryPort storyRepository,
                               EvidenceRepositoryPort evidenceRepository,
                               EvidenceAuthors authors,
                               ActivityLog activity,
                               EvidenceSubtasks subtasks) {
        this.evidences = evidences;
        this.storyRepository = storyRepository;
        this.evidenceRepository = evidenceRepository;
        this.authors = authors;
        this.activity = activity;
        this.subtasks = subtasks;
    }

    @Override
    public EvidenceView execute(LinkEvidenceCommand command) {
        Evidence evidence = evidences.editableBy(command.userId(), command.workspaceId(), command.evidenceId());
        UserStory story = storyRepository.findById(evidence.getStoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Story not found"));

        EvidenceCriteria.require(story, command.criterionId());
        String before = EvidenceCriteria.text(story, evidence.getCriterionId());

        if (!evidence.linkTo(command.criterionId())) {
            return authors.view(command.userId(), evidence);
        }

        Evidence saved = evidenceRepository.save(evidence);
        activity.record(saved.getWorkspaceId(), saved.getStoryId(), subtasks.key(saved), Actor.user(command.userId()),
                command.criterionId() == null ? ActivityType.EVIDENCE_UNLINKED : ActivityType.EVIDENCE_LINKED,
                before, EvidenceCriteria.text(story, saved.getCriterionId()));

        return authors.view(command.userId(), saved);
    }
}
