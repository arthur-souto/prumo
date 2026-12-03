package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.SubtaskRepositoryPort;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.story.Subtask;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class EvidenceSubtasks {

    private final SubtaskRepositoryPort subtaskRepository;

    public EvidenceSubtasks(SubtaskRepositoryPort subtaskRepository) {
        this.subtaskRepository = subtaskRepository;
    }

    public Map<UUID, String> keys(Collection<Evidence> evidences) {
        Set<UUID> ids = evidences.stream().map(Evidence::getSubtaskId).filter(Objects::nonNull).collect(Collectors.toSet());

        if (ids.isEmpty()) {
            return Map.of();
        }

        return subtaskRepository.findAllByIds(ids).stream().collect(Collectors.toMap(Subtask::getId, Subtask::getKey));
    }

    public String key(Evidence evidence) {
        return evidence.getSubtaskId() == null ? null : keys(List.of(evidence)).get(evidence.getSubtaskId());
    }
}
