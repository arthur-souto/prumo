package io.github.arthursouto.prumo.application.port.out;

import java.util.Collection;
import java.util.List;
import io.github.arthursouto.prumo.domain.model.board.Board;
import java.util.Optional;
import java.util.UUID;

public interface BoardRepositoryPort {

    Optional<Board> findByWorkspaceId(UUID workspaceId);

    List<Board> findAllByWorkspaceIds(Collection<UUID> workspaceIds);

    Board save(Board board);

    boolean existsByKeyPrefix(String keyPrefix);

    int allocateStoryNumber(UUID workspaceId);

    void deleteColumn(UUID columnId);
}
