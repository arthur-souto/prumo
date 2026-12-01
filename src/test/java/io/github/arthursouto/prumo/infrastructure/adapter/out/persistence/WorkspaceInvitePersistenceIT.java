package io.github.arthursouto.prumo.infrastructure.adapter.out.persistence;

import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.WorkspaceInvitePersistenceAdapter;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.ActivityPersistenceAdapter;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.WorkspaceActivityPersistenceAdapter;
import io.github.arthursouto.prumo.infrastructure.adapter.out.persistence.adapter.WorkspacePersistenceAdapter;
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

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({WorkspacePersistenceAdapter.class, WorkspaceActivityPersistenceAdapter.class, WorkspaceInvitePersistenceAdapter.class, ActivityPersistenceAdapter.class})
class WorkspaceInvitePersistenceIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Autowired
    private WorkspacePersistenceAdapter workspaces;

    @Autowired
    private WorkspaceInvitePersistenceAdapter invites;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    private Workspace workspace;
    private UUID adminId;

    private UUID user() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, name, email, role, enabled, created_at, updated_at) VALUES (?, 'U', ?, 'USER', true, now(), now())",
                id, id + "@test.dev");
        return id;
    }

    @BeforeEach
    void setUp() {
        adminId = user();
        workspace = workspaces.save(Workspace.create("Acme", "acme-" + UUID.randomUUID(), null, adminId));
    }

    private WorkspaceInvite issued(String email, String hash) {
        return invites.save(WorkspaceInvite.issue(workspace.getId(), email, WorkspaceRole.MEMBER, hash, adminId, NOW, NOW.plus(Duration.ofDays(7))));
    }

    @Test
    void anInviteIsFoundByItsHashAndListedWhileOpen() {
        WorkspaceInvite invite = issued("ada@example.com", "hash-" + UUID.randomUUID());

        assertThat(invites.findByTokenHash(invite.getTokenHash())).get().usingRecursiveComparison().isEqualTo(invite);
        assertThat(invites.findOpenByWorkspaceId(workspace.getId())).extracting(WorkspaceInvite::getId).containsExactly(invite.getId());
        assertThat(invites.existsOpenForEmail(workspace.getId(), "ada@example.com")).isTrue();
        assertThat(invites.existsOpenForEmail(workspace.getId(), "eve@example.com")).isFalse();
    }

    @Test
    void theDatabaseRefusesASecondOpenInviteForTheSameEmail() {
        issued(null, "hash-" + UUID.randomUUID());
        issued(null, "hash-" + UUID.randomUUID());
        issued("ada@example.com", "hash-" + UUID.randomUUID());

        assertThatThrownBy(() -> issued("ada@example.com", "hash-" + UUID.randomUUID())).isInstanceOf(ConflictException.class);
    }

    @Test
    void acceptingMarksTheInviteAndAddsTheMemberOnlyOnce() {
        WorkspaceInvite invite = issued(null, "hash-" + UUID.randomUUID());
        UUID first = user();
        UUID second = user();

        WorkspaceInvite forFirst = invites.findById(invite.getId()).orElseThrow();
        forFirst.accept(first, "a@test.dev", NOW.plusSeconds(1));
        Workspace current = workspaces.findById(workspace.getId()).orElseThrow();
        WorkspaceMember member = current.addMember(first, WorkspaceRole.MEMBER, NOW.plusSeconds(1));
        WorkspaceInvite forSecond = invites.findById(invite.getId()).orElseThrow();
        forSecond.accept(second, "b@test.dev", NOW.plusSeconds(2));
        WorkspaceMember late = workspaces.findById(workspace.getId()).orElseThrow().addMember(second, WorkspaceRole.MEMBER, NOW.plusSeconds(2));

        assertThat(invites.accept(forFirst, member)).isTrue();
        assertThat(invites.accept(forSecond, late)).isFalse();

        assertThat(workspaces.findById(workspace.getId()).orElseThrow().roleOf(first)).contains(WorkspaceRole.MEMBER);
        assertThat(workspaces.findById(workspace.getId()).orElseThrow().hasMember(second)).isFalse();
        assertThat(invites.findById(invite.getId()).orElseThrow().getAcceptedBy()).isEqualTo(first);
        assertThat(invites.findOpenByWorkspaceId(workspace.getId())).isEmpty();
    }

    @Test
    void anOldTokenOrAnExpiredInviteCannotBeAccepted() {
        WorkspaceInvite invite = issued(null, "hash-old-" + UUID.randomUUID());
        WorkspaceInvite renewed = invites.findById(invite.getId()).orElseThrow();
        renewed.reissue("hash-new-" + UUID.randomUUID(), NOW.plus(Duration.ofDays(7)));
        assertThat(invites.reissue(renewed)).isTrue();

        UUID userId = user();
        invite.accept(userId, "u@test.dev", NOW.plusSeconds(1));
        WorkspaceMember member = workspaces.findById(workspace.getId()).orElseThrow().addMember(userId, WorkspaceRole.MEMBER, NOW);
        assertThat(invites.accept(invite, member)).isFalse();

        WorkspaceInvite late = WorkspaceInvite.restore(renewed.getId(), renewed.getWorkspaceId(), null, WorkspaceRole.MEMBER,
                renewed.getTokenHash(), adminId, NOW, renewed.getExpiresAt(), renewed.getExpiresAt().plusSeconds(1), userId, null);
        assertThat(invites.accept(late, member)).isFalse();
        assertThat(invites.findByTokenHash(invite.getTokenHash())).isEmpty();
    }

    @Test
    void revokeAndReissueOnlyTouchAnOpenInvite() {
        WorkspaceInvite invite = issued(null, "hash-" + UUID.randomUUID());
        WorkspaceInvite revoked = invites.findById(invite.getId()).orElseThrow();
        revoked.revoke(NOW);

        assertThat(invites.revoke(revoked)).isTrue();
        assertThat(invites.revoke(revoked)).isFalse();
        assertThat(invites.reissue(invite)).isFalse();
        assertThat(invites.findById(invite.getId()).orElseThrow().getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    void aViewerInviteAndAViewerMemberRoundTripAndEveryOtherRoleIsKept() {
        WorkspaceInvite invite = invites.save(WorkspaceInvite.issue(workspace.getId(), null, WorkspaceRole.VIEWER, "hash-" + UUID.randomUUID(),
                adminId, NOW, NOW.plus(Duration.ofDays(7))));
        UUID viewer = user();
        UUID admin = user();
        UUID member = user();
        Workspace current = workspaces.findById(workspace.getId()).orElseThrow();
        current.addMember(viewer, WorkspaceRole.VIEWER, NOW);
        current.addMember(admin, WorkspaceRole.ADMIN, NOW);
        current.addMember(member, WorkspaceRole.MEMBER, NOW);
        workspaces.save(current);
        entityManager.flush();
        entityManager.clear();

        Workspace loaded = workspaces.findById(workspace.getId()).orElseThrow();
        assertThat(invites.findById(invite.getId()).orElseThrow().getRole()).isEqualTo(WorkspaceRole.VIEWER);
        assertThat(loaded.roleOf(viewer)).contains(WorkspaceRole.VIEWER);
        assertThat(loaded.roleOf(admin)).contains(WorkspaceRole.ADMIN);
        assertThat(loaded.roleOf(member)).contains(WorkspaceRole.MEMBER);
        assertThat(loaded.roleOf(adminId)).contains(WorkspaceRole.OWNER);
    }

    @Test
    void deletingTheWorkspaceRemovesItsInvites() {
        WorkspaceInvite invite = issued(null, "hash-" + UUID.randomUUID());

        workspaces.deleteById(workspace.getId());
        entityManager.flush();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM workspace_invites WHERE id = ?", Integer.class, invite.getId())).isZero();
    }
}
