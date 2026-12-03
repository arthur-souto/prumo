package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import java.util.UUID;

public record ColumnStoryCount(UUID columnId, long total) {
}
