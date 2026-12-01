package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence;

import io.github.arthursouto.prumo.domain.model.workspace.RoleChange;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivity;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceActivityType;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.ActivityPersistenceAdapter;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.WorkspaceActivityPersistenceAdapter;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.WorkspacePersistenceAdapter;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({WorkspacePersistenceAdapter.class, ActivityPersistenceAdapter.class, WorkspaceActivityPersistenceAdapter.class})
class WorkspaceActivityPersistenceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    private WorkspacePersistenceAdapter workspaces;

    @Autowired
    private WorkspaceActivityPersistenceAdapter history;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private Workspace workspace;
    private UUID ownerId;
    private UUID memberId;

    private UUID user() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, name, email, role, enabled, created_at, updated_at) VALUES (?, 'U', ?, 'USER', true, now(), now())",
                id, id + "@test.dev");
        return id;
    }

    @BeforeEach
    void setUp() {
        ownerId = user();
        memberId = user();
        Workspace created = Workspace.create("Acme", "acme-" + UUID.randomUUID(), null, ownerId);
        created.addMember(memberId, WorkspaceRole.MEMBER, NOW);
        workspace = workspaces.save(created);
    }

    private WorkspaceActivity demotion(UUID target) {
        return new WorkspaceActivity(UUID.randomUUID(), workspace.getId(), ownerId, target, WorkspaceActivityType.MEMBER_ROLE_CHANGED,
                "MEMBER", "VIEWER", NOW);
    }

    @Test
    void aRoleChangeAndItsEntryAreSavedTogether() {
        WorkspaceActivity entry = WorkspaceActivity.roleChanged(workspace.getId(), ownerId, new RoleChange(memberId, WorkspaceRole.MEMBER, WorkspaceRole.VIEWER));

        assertThat(workspaces.changeRole(workspace.getId(), memberId, WorkspaceRole.VIEWER, entry)).isTrue();
        entityManager.flush();
        entityManager.clear();

        assertThat(workspaces.findById(workspace.getId()).orElseThrow().roleOf(memberId)).contains(WorkspaceRole.VIEWER);
        assertThat(history.findByWorkspaceId(workspace.getId(), 10)).singleElement()
                .usingRecursiveComparison().ignoringFields("createdAt").isEqualTo(entry);
    }

    @Test
    void aMembershipThatIsGoneChangesNothingAndLeavesNoEntry() {
        UUID stranger = user();

        assertThat(workspaces.changeRole(workspace.getId(), stranger, WorkspaceRole.VIEWER, demotion(stranger))).isFalse();

        assertThat(history.findByWorkspaceId(workspace.getId(), 10)).isEmpty();
    }

    @Test
    void theHistoryComesNewestFirstLimitedAndOnlyForItsWorkspace() {
        Workspace other = workspaces.save(Workspace.create("Other", "other-" + UUID.randomUUID(), null, ownerId));
        WorkspaceActivity older = history.save(new WorkspaceActivity(UUID.randomUUID(), workspace.getId(), ownerId, memberId,
                WorkspaceActivityType.MEMBER_ROLE_CHANGED, "MEMBER", "ADMIN", NOW.minusSeconds(60)));
        WorkspaceActivity newer = history.save(new WorkspaceActivity(UUID.randomUUID(), workspace.getId(), ownerId, memberId,
                WorkspaceActivityType.MEMBER_ROLE_CHANGED, "ADMIN", "MEMBER", NOW));
        history.save(new WorkspaceActivity(UUID.randomUUID(), other.getId(), ownerId, memberId,
                WorkspaceActivityType.MEMBER_ROLE_CHANGED, "MEMBER", "VIEWER", NOW));

        assertThat(history.findByWorkspaceId(workspace.getId(), 10)).extracting(WorkspaceActivity::id).containsExactly(newer.id(), older.id());
        assertThat(history.findByWorkspaceId(workspace.getId(), 1)).extracting(WorkspaceActivity::id).containsExactly(newer.id());
    }

    @Test
    void deletingAUserKeepsTheEntryWithoutThemAndDeletingTheWorkspaceRemovesIt() {
        WorkspaceActivity entry = history.save(demotion(memberId));
        entityManager.flush();

        jdbc.update("DELETE FROM workspace_members WHERE user_id = ?", memberId);
        jdbc.update("DELETE FROM users WHERE id = ?", memberId);
        entityManager.clear();
        assertThat(history.findByWorkspaceId(workspace.getId(), 10)).singleElement()
                .satisfies(kept -> assertThat(kept.targetUserId()).isNull())
                .satisfies(kept -> assertThat(kept.actorId()).isEqualTo(ownerId));

        workspaces.deleteById(workspace.getId());
        entityManager.flush();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM workspace_activity WHERE id = ?", Integer.class, entry.id())).isZero();
    }
}
