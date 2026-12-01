package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.GithubFailure;
import io.github.arthursouto.prumo.application.exceptions.GithubIntegrationException;
import io.github.arthursouto.prumo.application.port.out.BoardRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.ConnectedRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.GithubConnectionRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.GithubPort;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.TokenCipherPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.result.PullRequestPage;
import io.github.arthursouto.prumo.application.port.out.result.RemotePullRequest;
import io.github.arthursouto.prumo.domain.model.board.Board;
import io.github.arthursouto.prumo.domain.model.board.ColumnKind;
import io.github.arthursouto.prumo.domain.model.github.ConnectedRepository;
import io.github.arthursouto.prumo.domain.model.github.GithubConnection;
import io.github.arthursouto.prumo.domain.model.story.PullRequest;
import io.github.arthursouto.prumo.domain.model.story.PullRequestState;
import io.github.arthursouto.prumo.domain.model.story.StoryKeys;
import io.github.arthursouto.prumo.domain.model.story.Subtask;
import io.github.arthursouto.prumo.domain.model.story.SubtaskStatus;
import io.github.arthursouto.prumo.domain.model.story.UserStory;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class PullRequestSyncer {

    /**
     * Sync error saved on a repository whose token belongs to someone who is no longer a member of its workspace, or
     * whose account was deleted (no connector at all). Their token is not used: an owner or admin syncs the repository
     * with their own token.
     */
    public static final String CONNECTOR_LEFT = "CONNECTOR_LEFT";

    private final GithubConnectionRepositoryPort connectionRepository;
    private final TokenCipherPort cipher;
    private final GithubPort github;
    private final StoryRepositoryPort storyRepository;
    private final SubtaskRepositoryPort subtaskRepository;
    private final SubtaskWorkflow workflow;
    private final BoardRepositoryPort boardRepository;
    private final ConnectedRepositoryPort repositoryPort;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final Clock clock;
    private final WorkspaceEvents events;

    public PullRequestSyncer(GithubConnectionRepositoryPort connectionRepository,
                             TokenCipherPort cipher,
                             GithubPort github,
                             StoryRepositoryPort storyRepository,
                             SubtaskRepositoryPort subtaskRepository,
                             SubtaskWorkflow workflow,
                             BoardRepositoryPort boardRepository,
                             ConnectedRepositoryPort repositoryPort,
                             WorkspaceRepositoryPort workspaceRepository,
                             Clock clock,
                             WorkspaceEvents events) {
        this.connectionRepository = connectionRepository;
        this.cipher = cipher;
        this.github = github;
        this.storyRepository = storyRepository;
        this.subtaskRepository = subtaskRepository;
        this.workflow = workflow;
        this.boardRepository = boardRepository;
        this.repositoryPort = repositoryPort;
        this.workspaceRepository = workspaceRepository;
        this.clock = clock;
        this.events = events;
    }

    public void sync(ConnectedRepository repository) {
        boolean connectorIsMember = workspaceRepository.findById(repository.getWorkspaceId())
                .filter(workspace -> workspace.hasMember(repository.getConnectedBy()))
                .isPresent();

        if (!connectorIsMember) {
            fail(repository, CONNECTOR_LEFT);
            return;
        }

        Optional<GithubConnection> connection = connectionRepository.findByUserId(repository.getConnectedBy());

        if (connection.isEmpty()) {
            fail(repository, GithubFailure.MISSING_TOKEN.name());
            return;
        }

        PullRequestPage page;

        try {
            page = github.listPullRequests(
                    cipher.decrypt(connection.get().tokenCipher()),
                    repository.getOwner(),
                    repository.getName(),
                    repository.getEtag()
            );
        } catch (GithubIntegrationException exception) {
            fail(repository, exception.getReason().name());
            return;
        }

        WorkspaceEvents.Batch batch = events.batch(repository.getWorkspaceId(), Actor.GITHUB);

        if (!page.notModified()) {
            Board board = boardRepository.findByWorkspaceId(repository.getWorkspaceId()).orElse(null);

            page.items().forEach(remote -> apply(repository, board, remote, batch));
        }

        repository.markSynced(clock.instant(), page.notModified() ? repository.getEtag() : page.etag());
        repositoryPort.save(repository);
        batch.publish();
    }

    private void fail(ConnectedRepository repository, String code) {
        repository.markFailed(clock.instant(), code);
        repositoryPort.save(repository);
    }

    /**
     * A key in the branch or title may name a subtask or a story. A subtask hit puts the pull request on the
     * subtask (and so on its story); a story hit alone keeps it on the story, as before.
     */
    private void apply(ConnectedRepository repository, Board board, RemotePullRequest remote, WorkspaceEvents.Batch events) {
        Set<String> keys = StoryKeys.extract(remote.branch(), remote.title());

        if (keys.isEmpty()) {
            return;
        }

        UUID workspaceId = repository.getWorkspaceId();
        Map<UUID, UserStory> stories = new LinkedHashMap<>();
        Map<UUID, List<Subtask>> subtasksByStory = new LinkedHashMap<>();

        for (Subtask subtask : subtaskRepository.findAllByWorkspaceIdAndKeys(workspaceId, keys)) {
            subtasksByStory.computeIfAbsent(subtask.getStoryId(), id -> new ArrayList<>()).add(subtask);
        }

        storyRepository.findAllByWorkspaceIdAndKeys(workspaceId, keys).forEach(story -> stories.put(story.getId(), story));
        subtasksByStory.keySet().forEach(storyId -> {
            if (!stories.containsKey(storyId)) {
                storyRepository.findById(storyId).ifPresent(story -> stories.put(storyId, story));
            }
        });

        for (UserStory story : stories.values()) {
            List<Subtask> subtasks = subtasksByStory.getOrDefault(story.getId(), List.of());
            Optional<PullRequest> existing = storyRepository.findPullRequest(story.getId(), repository.getId(), remote.number());
            boolean changed = existing.map(pullRequest -> pullRequest.state() != remote.state()).orElse(true);
            PullRequest tracked = existing
                    .map(pullRequest -> pullRequest.refreshed(
                            story.getId(),
                            remote.title(),
                            remote.state(),
                            remote.url(),
                            remote.branch(),
                            remote.updatedAt()
                    ))
                    .orElseGet(() -> PullRequest.track(
                            story.getId(),
                            repository.getId(),
                            remote.number(),
                            remote.title(),
                            remote.state(),
                            remote.url(),
                            remote.branch(),
                            remote.updatedAt()
                    ));

            PullRequest saved = subtasks.isEmpty() ? tracked : tracked.forSubtask(subtasks.get(0).getId());
            storyRepository.savePullRequest(saved);

            if (!existing.map(saved::equals).orElse(false)) {
                events.storyUpdated(story, List.of("pullRequests"));
                if (!subtasks.isEmpty()) {
                    events.subtaskUpdated(subtasks.get(0), List.of("pullRequests"));
                }
            }

            if (!changed || board == null || !board.isAutomationEnabled()) {
                continue;
            }

            if (subtasks.isEmpty()) {
                automate(board, story, remote.state(), events);
            } else {
                subtasks.forEach(subtask -> automate(board, subtask, remote.state(), events));
            }
        }
    }

    /**
     * Open puts the subtask in review and merged finishes it. A pull request closed without merging sends it back to
     * in progress, but only when it is in review and no other pull request of the subtask is still open: a closed
     * attempt must not undo a subtask that is finished, nor one whose other pull request is still being reviewed.
     */
    private void automate(Board board, Subtask subtask, PullRequestState state, WorkspaceEvents.Batch events) {
        switch (state) {
            case OPEN -> workflow.changeStatus(board, subtask, SubtaskStatus.IN_REVIEW, Actor.GITHUB, events);
            case MERGED -> workflow.changeStatus(board, subtask, SubtaskStatus.DONE, Actor.GITHUB, events);
            case CLOSED -> {
                if (subtask.getStatus() == SubtaskStatus.IN_REVIEW
                        && !anyOpen(storyRepository.findPullRequestsBySubtaskId(subtask.getId()))) {
                    workflow.changeStatus(board, subtask, SubtaskStatus.IN_PROGRESS, Actor.GITHUB, events);
                }
            }
        }
    }

    /** The same rule for a story that no subtask took part in: the card moves between the review and progress columns. */
    private void automate(Board board, UserStory story, PullRequestState state, WorkspaceEvents.Batch events) {
        switch (state) {
            case OPEN -> workflow.moveStory(board, story, ColumnKind.IN_REVIEW, Actor.GITHUB, events);
            case MERGED -> workflow.moveStory(board, story, ColumnKind.DONE, Actor.GITHUB, events);
            case CLOSED -> {
                boolean inReview = board.ofKind(ColumnKind.IN_REVIEW)
                        .map(column -> column.getId().equals(story.getColumnId()))
                        .orElse(false);

                if (inReview && !anyOpen(storyRepository.findPullRequestsOfStoryWithoutSubtask(story.getId()))) {
                    workflow.moveStory(board, story, ColumnKind.IN_PROGRESS, Actor.GITHUB, events);
                }
            }
        }
    }

    private static boolean anyOpen(List<PullRequest> pullRequests) {
        return pullRequests.stream().anyMatch(pullRequest -> pullRequest.state() == PullRequestState.OPEN);
    }
}
