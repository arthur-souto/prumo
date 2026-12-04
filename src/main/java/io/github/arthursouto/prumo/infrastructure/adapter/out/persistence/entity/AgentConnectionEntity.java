package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_connections")
public class AgentConnectionEntity {

    @Embeddable
    public record Key(@Column(name = "token_id") UUID tokenId,
                      @Column(name = "client_name") String clientName) implements Serializable {
    }

    @EmbeddedId
    private Key key;

    @Column(name = "client_version")
    private String clientVersion;

    @Column(name = "last_connected_at", nullable = false)
    private Instant lastConnectedAt;

    protected AgentConnectionEntity() {
    }

    public AgentConnectionEntity(Key key, String clientVersion, Instant lastConnectedAt) {
        this.key = key;
        this.clientVersion = clientVersion;
        this.lastConnectedAt = lastConnectedAt;
    }

    public Key getKey() {
        return key;
    }

    public String getClientVersion() {
        return clientVersion;
    }

    public Instant getLastConnectedAt() {
        return lastConnectedAt;
    }
}
