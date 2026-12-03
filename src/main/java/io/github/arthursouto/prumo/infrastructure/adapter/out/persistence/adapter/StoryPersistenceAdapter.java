package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.ColumnStoryCount;
import io.github.arthursouto.prumo.application.port.out.StoryRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.query.StorySearchCriteria;
import io.github.arthursouto.prumo.application.port.out.result.PageResult;
import io.github.arthursouto.prumo.domain.exceptions.StoryChangedException;
import io.github.arthursouto.prumo.domain.model.story.PullRequest;
import io.github.arthursouto.prumo.domain.model.story.UserStory;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.PullRequestEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.StoryChecklistItemEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.StoryLabelEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.UserStoryEntity;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.PullRequestJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.StoryChecklistItemJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.StoryLabelJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.UserStoryJpaRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa.UserStorySearchRepository;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.mapper.StoryMapper;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class StoryPersistenceAdapter implements StoryRepositoryPort {

    private static final Comparator<UserStory> BY_RANK = Comparator
            .comparing(UserStory::getRank)
            .thenComparing(UserStory::getId);

    private final UserStoryJpaRepository storyRepository;
    private final StoryLabelJpaRepository labelRepository;
    private final StoryChecklistItemJpaRepository itemRepository;
    private final PullRequestJpaRepository pullRequestRepository;
    private final UserStorySearchRepository searchRepository;

    public StoryPersistenceAdapter(UserStoryJpaRepository storyRepository,
                                   StoryLabelJpaRepository labelRepository,
                                   StoryChecklistItemJpaRepository itemRepository,
                                   PullRequestJpaRepository pullRequestRepository,
                                   UserStorySearchRepository searchRepository) {
        this.storyRepository = storyRepository;
        this.labelRepository = labelRepository;
        this.itemRepository = itemRepository;
        this.pullRequestRepository = pullRequestRepository;
        this.searchRepository = searchRepository;
    }

    @Override
    @Transactional
    public UserStory save(UserStory story) {
        return saveAll(List.of(story)).get(0);
    }

    /**
     * Saves the stories. A story read earlier is saved only if its row still has the version it was read with; if a
     * colleague wrote it in between, nothing is written (the version check fails before the labels and checklist items
     * are touched) and a {@link StoryChangedException} is thrown.
     */
    @Override
    @Transactional
    public List<UserStory> saveAll(List<UserStory> stories) {
        List<UserStoryEntity> saved;

        try {
            saved = storyRepository.saveAllAndFlush(stories.stream().map(StoryMapper::toEntity).toList());
        } catch (ObjectOptimisticLockingFailureException stale) {
            throw new StoryChangedException();
        }

        for (UserStory story : stories) {
            labelRepository.deleteByStoryId(story.getId());
            itemRepository.deleteByStoryId(story.getId());
            labelRepository.saveAll(StoryMapper.labelEntities(story));
            itemRepository.saveAll(StoryMapper.itemEntities(story));
        }

        labelRepository.flush();

        return hydrate(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserStory> findById(UUID id) {
        return storyRepository.findById(id).map(entity -> hydrate(List.of(entity)).get(0));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserStory> findByWorkspaceIdAndKey(UUID workspaceId, String key) {
        return storyRepository.findByWorkspaceIdAndStoryKey(workspaceId, key)
                .map(entity -> hydrate(List.of(entity)).get(0));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserStory> findAllByWorkspaceId(UUID workspaceId) {
        return hydrate(storyRepository.findByWorkspaceId(workspaceId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserStory> findAllByColumnId(UUID columnId) {
        return hydrate(storyRepository.findByColumnId(columnId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserStory> findAllBySprintIds(Collection<UUID> sprintIds) {
        if (sprintIds.isEmpty()) {
            return List.of();
        }
        return hydrate(storyRepository.findBySprintIdIn(sprintIds));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<UserStory> search(StorySearchCriteria criteria) {
        List<UserStoryEntity> page = searchRepository.find(criteria);

        return new PageResult<>(inOrder(page), criteria.page(), criteria.size(), total(criteria, page.size()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserStory> findAllByWorkspaceIdAndKeys(UUID workspaceId, Collection<String> keys) {
        return hydrate(storyRepository.findByWorkspaceIdAndStoryKeyIn(workspaceId, keys));
    }

    @Override
    public Map<UUID, Long> countByColumn(Collection<UUID> workspaceIds) {
        return storyRepository.countByColumn(workspaceIds).stream()
                .collect(Collectors.toMap(ColumnStoryCount::columnId, ColumnStoryCount::total));
    }

    @Override
    public long countByWorkspaceId(UUID workspaceId) {
        return storyRepository.countByWorkspaceId(workspaceId);
    }

    @Override
    public void deleteById(UUID id) {
        storyRepository.deleteById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PullRequest> findPullRequest(UUID storyId, UUID repositoryId, int number) {
        return pullRequestRepository.findByStoryIdAndRepositoryIdAndNumber(storyId, repositoryId, number)
                .map(StoryMapper::toDomain);
    }

    @Override
    @Transactional
    public PullRequest savePullRequest(PullRequest pullRequest) {
        return StoryMapper.toDomain(pullRequestRepository.save(StoryMapper.toEntity(pullRequest)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PullRequest> findPullRequestsBySubtaskId(UUID subtaskId) {
        return pullRequestRepository.findBySubtaskId(subtaskId).stream().map(StoryMapper::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PullRequest> findPullRequestsOfStoryWithoutSubtask(UUID storyId) {
        return pullRequestRepository.findByStoryIdAndSubtaskIdIsNull(storyId).stream().map(StoryMapper::toDomain).toList();
    }

    private long total(StorySearchCriteria criteria, int found) {
        if (found > 0 && found < criteria.size() || found == 0 && criteria.page() == 0) {
            return (long) criteria.offset() + found;
        }
        return searchRepository.count(criteria);
    }

    private List<UserStory> hydrate(List<UserStoryEntity> entities) {
        return inOrder(entities).stream().sorted(BY_RANK).toList();
    }

    private List<UserStory> inOrder(List<UserStoryEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }

        List<UUID> ids = entities.stream().map(UserStoryEntity::getId).toList();
        Map<UUID, List<StoryLabelEntity>> labels = labelRepository.findByStoryIdIn(ids).stream()
                .collect(Collectors.groupingBy(StoryLabelEntity::getStoryId));
        Map<UUID, List<StoryChecklistItemEntity>> items = itemRepository.findByStoryIdIn(ids).stream()
                .collect(Collectors.groupingBy(StoryChecklistItemEntity::getStoryId));
        Map<UUID, List<PullRequestEntity>> pullRequests = pullRequestRepository.findByStoryIdIn(ids).stream()
                .collect(Collectors.groupingBy(PullRequestEntity::getStoryId));

        return entities.stream()
                .map(entity -> StoryMapper.toDomain(
                        entity,
                        labels.getOrDefault(entity.getId(), List.of()),
                        items.getOrDefault(entity.getId(), List.of()),
                        pullRequests.getOrDefault(entity.getId(), List.of())
                ))
                .toList();
    }
}
