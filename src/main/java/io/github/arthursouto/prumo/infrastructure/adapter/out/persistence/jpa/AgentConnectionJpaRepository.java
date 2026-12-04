package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.jpa;

import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity.AgentConnectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AgentConnectionJpaRepository extends JpaRepository<AgentConnectionEntity, AgentConnectionEntity.Key> {

    @Query("select c from AgentConnectionEntity c where c.key.tokenId in :tokenIds order by c.lastConnectedAt desc")
    List<AgentConnectionEntity> findAllByTokenIds(@Param("tokenIds") Collection<UUID> tokenIds);
}
