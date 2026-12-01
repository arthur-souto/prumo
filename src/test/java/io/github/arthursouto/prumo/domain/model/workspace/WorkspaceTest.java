package io.github.arthursouto.prumo.domain.model.workspace;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkspaceTest {

    @Test
    void createMakesTheCreatorTheOwnerAndOnlyMember() {
        UUID ownerId = UUID.randomUUID();

        Workspace workspace = Workspace.create("Acme", "acme", "Desc", ownerId);

        assertThat(workspace.getId()).isNotNull();
        assertThat(workspace.getName()).isEqualTo("Acme");
        assertThat(workspace.getSlug()).isEqualTo("acme");
        assertThat(workspace.getDescription()).isEqualTo("Desc");
        assertThat(workspace.getOwnerId()).isEqualTo(ownerId);
        assertThat(workspace.getCreatedAt()).isEqualTo(workspace.getUpdatedAt());
        assertThat(workspace.getMembers()).hasSize(1);
        assertThat(workspace.getMembers().get(0).getWorkspaceId()).isEqualTo(workspace.getId());
        assertThat(workspace.roleOf(ownerId)).contains(WorkspaceRole.OWNER);
    }

    @Test
    void updateChangesNameAndDescriptionButKeepsTheSlug() {
        Workspace workspace = Workspace.create("Acme", "acme", "Old", UUID.randomUUID());

        workspace.update("New", null);

        assertThat(workspace.getName()).isEqualTo("New");
        assertThat(workspace.getDescription()).isNull();
        assertThat(workspace.getSlug()).isEqualTo("acme");
        assertThat(workspace.getUpdatedAt()).isAfterOrEqualTo(workspace.getCreatedAt());
    }

    @Test
    void ownerCanEditAndDeleteWhileStrangersCannot() {
        Workspace workspace = Workspace.create("Acme", "acme", null, UUID.randomUUID());

        assertThat(workspace.canEdit(workspace.getOwnerId())).isTrue();
        assertThat(workspace.canDelete(workspace.getOwnerId())).isTrue();
        assertThat(workspace.canEdit(UUID.randomUUID())).isFalse();
        assertThat(workspace.canDelete(UUID.randomUUID())).isFalse();
    }

    @Test
    void membershipQueriesOnlyKnowTheMembers() {
        Workspace workspace = Workspace.create("Acme", "acme", null, UUID.randomUUID());
        UUID stranger = UUID.randomUUID();

        assertThat(workspace.hasMember(workspace.getOwnerId())).isTrue();
        assertThat(workspace.hasMember(stranger)).isFalse();
        assertThat(workspace.roleOf(stranger)).isEmpty();
    }

    @Test
    void addMemberJoinsSomeoneWithTheGivenRole() {
        Workspace workspace = Workspace.create("Acme", "acme", null, UUID.randomUUID());
        UUID userId = UUID.randomUUID();
        Instant joinedAt = Instant.parse("2026-12-01T12:00:00Z");

        WorkspaceMember member = workspace.addMember(userId, WorkspaceRole.ADMIN, joinedAt);

        assertThat(member.getWorkspaceId()).isEqualTo(workspace.getId());
        assertThat(member.getUserId()).isEqualTo(userId);
        assertThat(member.getCreatedAt()).isEqualTo(joinedAt);
        assertThat(workspace.getMembers()).hasSize(2).contains(member);
        assertThat(workspace.roleOf(userId)).contains(WorkspaceRole.ADMIN);
        assertThat(workspace.canEdit(userId)).isTrue();
        assertThat(workspace.canDelete(userId)).isFalse();
    }

    @Test
    void addMemberRefusesASecondOwnerAndSomeoneAlreadyInside() {
        Workspace workspace = Workspace.create("Acme", "acme", null, UUID.randomUUID());
        UUID userId = UUID.randomUUID();
        workspace.addMember(userId, WorkspaceRole.MEMBER, Instant.now());

        assertThatThrownBy(() -> workspace.addMember(UUID.randomUUID(), WorkspaceRole.OWNER, Instant.now()))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> workspace.addMember(userId, WorkspaceRole.ADMIN, Instant.now()))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> workspace.addMember(workspace.getOwnerId(), WorkspaceRole.MEMBER, Instant.now()))
                .isInstanceOf(ConflictException.class);
        assertThat(workspace.getMembers()).hasSize(2);
        assertThat(workspace.roleOf(userId)).contains(WorkspaceRole.MEMBER);
    }

    @Test
    void theMemberListCannotBeChangedFromOutside() {
        Workspace workspace = Workspace.create("Acme", "acme", null, UUID.randomUUID());

        assertThatThrownBy(() -> workspace.getMembers().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
