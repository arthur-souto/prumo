package io.github.arthursouto.prumo.domain.model.workspace;

import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.DomainException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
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

    private static final Instant JOINED = Instant.parse("2026-12-01T12:00:00Z");

    private record Team(Workspace workspace, UUID owner, UUID admin, UUID member) {
    }

    private static Team team() {
        UUID owner = UUID.randomUUID();
        UUID admin = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Workspace workspace = Workspace.create("Acme", "acme", null, owner);
        workspace.addMember(admin, WorkspaceRole.ADMIN, JOINED);
        workspace.addMember(member, WorkspaceRole.MEMBER, JOINED);
        return new Team(workspace, owner, admin, member);
    }

    private static List<UUID> memberIds(Workspace workspace) {
        return workspace.getMembers().stream().map(WorkspaceMember::getUserId).toList();
    }

    @Test
    void ownersAndAdminsRemoveMembersAndOtherAdmins() {
        Team team = team();
        UUID otherAdmin = UUID.randomUUID();
        team.workspace().addMember(otherAdmin, WorkspaceRole.ADMIN, JOINED);

        WorkspaceMember removed = team.workspace().removeMember(team.admin(), team.member());
        team.workspace().removeMember(team.owner(), otherAdmin);

        assertThat(removed.getUserId()).isEqualTo(team.member());
        assertThat(memberIds(team.workspace())).containsExactlyInAnyOrder(team.owner(), team.admin());
        assertThat(team.workspace().hasMember(team.member())).isFalse();
    }

    @Test
    void aMemberCannotRemoveAnyone() {
        Team team = team();
        UUID colleague = UUID.randomUUID();
        team.workspace().addMember(colleague, WorkspaceRole.MEMBER, JOINED);

        assertThatThrownBy(() -> team.workspace().removeMember(team.member(), colleague)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> team.workspace().removeMember(team.member(), team.admin())).isInstanceOf(ForbiddenException.class);
        assertThat(team.workspace().getMembers()).hasSize(4);
    }

    @Test
    void nobodyRemovesTheOwner() {
        Team team = team();

        assertThatThrownBy(() -> team.workspace().removeMember(team.admin(), team.owner()))
                .isInstanceOf(ForbiddenException.class)
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.OWNER_PROTECTED);
        assertThat(team.workspace().hasMember(team.owner())).isTrue();
    }

    @Test
    void removingSomeoneWhoIsNotAMemberIsNotFound() {
        Team team = team();

        assertThatThrownBy(() -> team.workspace().removeMember(team.admin(), UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void membersAndAdminsLeaveButTheOwnerCannot() {
        Team team = team();

        team.workspace().leave(team.member());
        team.workspace().leave(team.admin());

        assertThat(memberIds(team.workspace())).containsExactly(team.owner());
        assertThatThrownBy(() -> team.workspace().leave(team.owner()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Delete the workspace instead")
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.OWNER_CANNOT_LEAVE);
        assertThatThrownBy(() -> team.workspace().leave(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void removingYourselfFollowsTheRulesOfLeaving() {
        Team team = team();

        team.workspace().removeMember(team.member(), team.member());

        assertThat(team.workspace().hasMember(team.member())).isFalse();
        assertThatThrownBy(() -> team.workspace().removeMember(team.owner(), team.owner()))
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.OWNER_CANNOT_LEAVE);
    }

    @Test
    void theLastOwnerOrAdminCannotLeaveOrBeRemoved() {
        UUID owner = UUID.randomUUID();
        UUID admin = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Workspace workspace = Workspace.restore(UUID.randomUUID(), "Acme", "acme", null, null, owner, List.of(
                WorkspaceMember.restore(UUID.randomUUID(), UUID.randomUUID(), admin, WorkspaceRole.ADMIN, JOINED),
                WorkspaceMember.restore(UUID.randomUUID(), UUID.randomUUID(), member, WorkspaceRole.MEMBER, JOINED)
        ), JOINED, JOINED);

        assertThatThrownBy(() -> workspace.leave(admin))
                .isInstanceOf(ConflictException.class)
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.LAST_ADMIN);
        assertThatThrownBy(() -> workspace.removeMember(admin, admin))
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.LAST_ADMIN);

        workspace.removeMember(admin, member);

        assertThat(memberIds(workspace)).containsExactly(admin);
    }

    @Test
    void ownersAndAdminsChangeTheRolesOfMembersAndOtherAdmins() {
        Team team = team();

        RoleChange demoted = team.workspace().changeRole(team.admin(), team.member(), WorkspaceRole.VIEWER);
        RoleChange admin = team.workspace().changeRole(team.owner(), team.admin(), WorkspaceRole.MEMBER);

        assertThat(demoted).isEqualTo(new RoleChange(team.member(), WorkspaceRole.MEMBER, WorkspaceRole.VIEWER));
        assertThat(demoted.changed()).isTrue();
        assertThat(admin).isEqualTo(new RoleChange(team.admin(), WorkspaceRole.ADMIN, WorkspaceRole.MEMBER));
        assertThat(team.workspace().roleOf(team.member())).contains(WorkspaceRole.VIEWER);
        assertThat(team.workspace().roleOf(team.admin())).contains(WorkspaceRole.MEMBER);
        assertThat(team.workspace().can(team.member(), Permission.EDIT_STORIES)).isFalse();
    }

    @Test
    void membersAndViewersCannotChangeRolesNotEvenTheirOwnAndThePermissionComesBeforeTheTarget() {
        Team team = team();
        UUID viewer = UUID.randomUUID();
        team.workspace().addMember(viewer, WorkspaceRole.VIEWER, JOINED);

        assertThatThrownBy(() -> team.workspace().changeRole(team.member(), team.member(), WorkspaceRole.ADMIN))
                .isInstanceOfSatisfying(PermissionDeniedException.class, denied -> assertThat(denied.getPermission()).isEqualTo("MANAGE_MEMBERS"));
        assertThatThrownBy(() -> team.workspace().changeRole(viewer, viewer, WorkspaceRole.MEMBER))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> team.workspace().changeRole(team.member(), UUID.randomUUID(), WorkspaceRole.VIEWER))
                .isInstanceOf(PermissionDeniedException.class);
        assertThatThrownBy(() -> team.workspace().changeRole(UUID.randomUUID(), team.member(), WorkspaceRole.VIEWER))
                .isInstanceOf(PermissionDeniedException.class);

        assertThat(team.workspace().roleOf(team.member())).contains(WorkspaceRole.MEMBER);
        assertThat(team.workspace().roleOf(viewer)).contains(WorkspaceRole.VIEWER);
    }

    @Test
    void theOwnersRoleIsUntouchedAndNobodyBecomesOwner() {
        Team team = team();

        assertThatThrownBy(() -> team.workspace().changeRole(team.admin(), team.owner(), WorkspaceRole.ADMIN))
                .isInstanceOf(ForbiddenException.class)
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.OWNER_PROTECTED);
        assertThatThrownBy(() -> team.workspace().changeRole(team.owner(), team.owner(), WorkspaceRole.MEMBER))
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.OWNER_PROTECTED);
        assertThatThrownBy(() -> team.workspace().changeRole(team.owner(), team.admin(), WorkspaceRole.OWNER))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(team.workspace().roleOf(team.owner())).contains(WorkspaceRole.OWNER);
        assertThat(team.workspace().roleOf(team.admin())).contains(WorkspaceRole.ADMIN);
    }

    @Test
    void theSameRoleChangesNothingAndAMissingTargetIsNotFound() {
        Team team = team();

        RoleChange same = team.workspace().changeRole(team.admin(), team.member(), WorkspaceRole.MEMBER);

        assertThat(same.changed()).isFalse();
        assertThat(team.workspace().roleOf(team.member())).contains(WorkspaceRole.MEMBER);
        assertThatThrownBy(() -> team.workspace().changeRole(team.admin(), UUID.randomUUID(), WorkspaceRole.MEMBER))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void theLastOwnerOrAdminCannotLoseTheRoleButAnAdminWithAnOwnerAroundCan() {
        UUID admin = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Workspace ownerless = Workspace.restore(UUID.randomUUID(), "Acme", "acme", null, null, UUID.randomUUID(), List.of(
                WorkspaceMember.restore(UUID.randomUUID(), UUID.randomUUID(), admin, WorkspaceRole.ADMIN, JOINED),
                WorkspaceMember.restore(UUID.randomUUID(), UUID.randomUUID(), member, WorkspaceRole.MEMBER, JOINED)
        ), JOINED, JOINED);

        assertThatThrownBy(() -> ownerless.changeRole(admin, admin, WorkspaceRole.MEMBER))
                .isInstanceOf(ConflictException.class)
                .extracting(error -> ((DomainException) error).getCode()).isEqualTo(Workspace.LAST_ADMIN);
        assertThat(ownerless.roleOf(admin)).contains(WorkspaceRole.ADMIN);

        Team team = team();
        team.workspace().changeRole(team.admin(), team.admin(), WorkspaceRole.VIEWER);

        assertThat(team.workspace().roleOf(team.admin())).contains(WorkspaceRole.VIEWER);
    }
}
