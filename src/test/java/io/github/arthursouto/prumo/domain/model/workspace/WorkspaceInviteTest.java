package io.github.arthursouto.prumo.domain.model.workspace;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceInviteTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final Instant EXPIRY = NOW.plus(Duration.ofDays(7));

    private final UUID workspaceId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private WorkspaceInvite open(String email) {
        return WorkspaceInvite.issue(workspaceId, email, WorkspaceRole.MEMBER, "hash-1", adminId, NOW, EXPIRY);
    }

    @Test
    void issueCreatesAPendingInviteWithTheGivenRoleAndValidity() {
        WorkspaceInvite invite = WorkspaceInvite.issue(workspaceId, "ada@example.com", WorkspaceRole.ADMIN, "hash-1", adminId, NOW, EXPIRY);

        assertThat(invite.getId()).isNotNull();
        assertThat(invite.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(invite.getEmail()).isEqualTo("ada@example.com");
        assertThat(invite.getRole()).isEqualTo(WorkspaceRole.ADMIN);
        assertThat(invite.getTokenHash()).isEqualTo("hash-1");
        assertThat(invite.getInvitedBy()).isEqualTo(adminId);
        assertThat(invite.getCreatedAt()).isEqualTo(NOW);
        assertThat(invite.getExpiresAt()).isEqualTo(EXPIRY);
        assertThat(invite.stateAt(NOW)).isEqualTo(InviteState.PENDING);
        assertThat(invite.isOpen()).isTrue();
    }

    @Test
    void anInviteNeverGrantsOwnership() {
        assertThatThrownBy(() -> WorkspaceInvite.issue(workspaceId, null, WorkspaceRole.OWNER, "hash-1", adminId, NOW, EXPIRY))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void anInviteCanMakeSomeoneAViewer() {
        WorkspaceInvite invite = WorkspaceInvite.issue(workspaceId, null, WorkspaceRole.VIEWER, "hash-v", adminId, NOW, EXPIRY);

        assertThat(invite.getRole()).isEqualTo(WorkspaceRole.VIEWER);
    }

    @Test
    void itExpiresExactlyAtItsExpiryAndNotBefore() {
        WorkspaceInvite invite = open(null);

        assertThat(invite.stateAt(EXPIRY.minusMillis(1))).isEqualTo(InviteState.PENDING);
        assertThat(invite.stateAt(EXPIRY)).isEqualTo(InviteState.EXPIRED);
        assertThat(invite.stateAt(EXPIRY.plus(Duration.ofDays(30)))).isEqualTo(InviteState.EXPIRED);
        assertThat(invite.isOpen()).isTrue();
    }

    @Test
    void acceptingRecordsWhoAndWhenAndIsFinal() {
        WorkspaceInvite invite = open(null);

        invite.accept(userId, "anyone@example.com", NOW.plusSeconds(60));

        assertThat(invite.getAcceptedBy()).isEqualTo(userId);
        assertThat(invite.getAcceptedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(invite.stateAt(EXPIRY.plusSeconds(1))).isEqualTo(InviteState.ACCEPTED);
        assertThat(invite.isOpen()).isFalse();
        assertThatThrownBy(() -> invite.accept(UUID.randomUUID(), "other@example.com", NOW.plusSeconds(120)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void anInviteWithAnEmailOnlyAdmitsThatEmailIgnoringCase() {
        WorkspaceInvite invite = open("ada@example.com");

        assertThat(invite.admits("Ada@Example.COM")).isTrue();
        assertThat(invite.admits("eve@example.com")).isFalse();
        assertThat(open(null).admits("whoever@example.com")).isTrue();
        assertThatThrownBy(() -> invite.accept(userId, "eve@example.com", NOW)).isInstanceOf(ForbiddenException.class);
        assertThat(invite.isOpen()).isTrue();

        invite.accept(userId, "ADA@example.com", NOW);

        assertThat(invite.stateAt(NOW)).isEqualTo(InviteState.ACCEPTED);
    }

    @Test
    void anExpiredOrRevokedInviteCannotBeAccepted() {
        WorkspaceInvite expired = open(null);
        WorkspaceInvite revoked = open(null);
        revoked.revoke(NOW);

        assertThatThrownBy(() -> expired.accept(userId, "a@example.com", EXPIRY)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");
        assertThatThrownBy(() -> revoked.accept(userId, "a@example.com", NOW)).isInstanceOf(ConflictException.class)
                .hasMessageContaining("revoked");
        assertThat(expired.getAcceptedAt()).isNull();
    }

    @Test
    void revokingClosesTheInviteEvenAfterItExpired() {
        WorkspaceInvite invite = open(null);

        invite.revoke(EXPIRY.plusSeconds(5));

        assertThat(invite.getRevokedAt()).isEqualTo(EXPIRY.plusSeconds(5));
        assertThat(invite.stateAt(NOW)).isEqualTo(InviteState.REVOKED);
        assertThat(invite.isOpen()).isFalse();
        assertThatThrownBy(() -> invite.revoke(NOW)).isInstanceOf(ConflictException.class);
    }

    @Test
    void reissuingSwapsTheTokenAndRenewsAnExpiredInvite() {
        WorkspaceInvite invite = open(null);
        Instant later = EXPIRY.plus(Duration.ofDays(1));

        invite.reissue("hash-2", later.plus(Duration.ofDays(7)));

        assertThat(invite.getTokenHash()).isEqualTo("hash-2");
        assertThat(invite.getExpiresAt()).isEqualTo(later.plus(Duration.ofDays(7)));
        assertThat(invite.getCreatedAt()).isEqualTo(NOW);
        assertThat(invite.stateAt(later)).isEqualTo(InviteState.PENDING);
    }

    @Test
    void aUsedOrRevokedInviteCannotGetANewLink() {
        WorkspaceInvite accepted = open(null);
        accepted.accept(userId, "a@example.com", NOW);
        WorkspaceInvite revoked = open(null);
        revoked.revoke(NOW);

        assertThatThrownBy(() -> accepted.reissue("hash-2", EXPIRY)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> revoked.reissue("hash-2", EXPIRY)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> accepted.revoke(NOW)).isInstanceOf(ConflictException.class);
        assertThat(accepted.getTokenHash()).isEqualTo("hash-1");
    }

    @Test
    void restoreKeepsEveryField() {
        UUID id = UUID.randomUUID();

        WorkspaceInvite invite = WorkspaceInvite.restore(id, workspaceId, "ada@example.com", WorkspaceRole.ADMIN, "hash", adminId,
                NOW, EXPIRY, NOW.plusSeconds(1), userId, null);

        assertThat(invite.getId()).isEqualTo(id);
        assertThat(invite.getAcceptedBy()).isEqualTo(userId);
        assertThat(invite.getRevokedAt()).isNull();
        assertThat(invite.stateAt(NOW)).isEqualTo(InviteState.ACCEPTED);
    }
}
