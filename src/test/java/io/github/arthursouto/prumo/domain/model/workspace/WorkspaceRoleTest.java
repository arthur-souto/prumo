package io.github.arthursouto.prumo.domain.model.workspace;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.EnumSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class WorkspaceRoleTest {

    @ParameterizedTest(name = "{0} grants {1}: {2}")
    @CsvSource({
            "OWNER,  VIEW,             true",
            "OWNER,  COMMENT,          true",
            "OWNER,  EDIT_STORIES,     true",
            "OWNER,  DELETE_STORIES,   true",
            "OWNER,  MANAGE_WORKSPACE, true",
            "OWNER,  MANAGE_MEMBERS,   true",
            "OWNER,  DELETE_WORKSPACE, true",
            "ADMIN,  VIEW,             true",
            "ADMIN,  COMMENT,          true",
            "ADMIN,  EDIT_STORIES,     true",
            "ADMIN,  DELETE_STORIES,   true",
            "ADMIN,  MANAGE_WORKSPACE, true",
            "ADMIN,  MANAGE_MEMBERS,   true",
            "ADMIN,  DELETE_WORKSPACE, false",
            "MEMBER, VIEW,             true",
            "MEMBER, COMMENT,          true",
            "MEMBER, EDIT_STORIES,     true",
            "MEMBER, DELETE_STORIES,   false",
            "MEMBER, MANAGE_WORKSPACE, false",
            "MEMBER, MANAGE_MEMBERS,   false",
            "MEMBER, DELETE_WORKSPACE, false",
            "VIEWER, VIEW,             true",
            "VIEWER, COMMENT,          false",
            "VIEWER, EDIT_STORIES,     false",
            "VIEWER, DELETE_STORIES,   false",
            "VIEWER, MANAGE_WORKSPACE, false",
            "VIEWER, MANAGE_MEMBERS,   false",
            "VIEWER, DELETE_WORKSPACE, false",
    })
    void theMatrix(WorkspaceRole role, Permission permission, boolean granted) {
        assertThat(role.grants(permission)).isEqualTo(granted);
        assertThat(role.permissions().contains(permission)).isEqualTo(granted);
    }

    @ParameterizedTest
    @CsvSource({"OWNER", "ADMIN", "MEMBER", "VIEWER"})
    void theMatrixCoversEveryRoleAndPermissionAndCannotBeChangedFromOutside(WorkspaceRole role) {
        role.permissions().clear();

        assertThat(role.grants(Permission.VIEW)).isTrue();
        assertThat(EnumSet.allOf(Permission.class)).hasSize(7);
    }

    @ParameterizedTest
    @CsvSource({"OWNER", "ADMIN", "MEMBER", "VIEWER"})
    void aWorkspaceAnswersWithTheMatrixOfTheMembersRole(WorkspaceRole role) {
        UUID ownerId = UUID.randomUUID();
        UUID userId = role == WorkspaceRole.OWNER ? ownerId : UUID.randomUUID();
        Workspace workspace = Workspace.create("Acme", "acme", null, ownerId);
        if (role != WorkspaceRole.OWNER) {
            workspace.addMember(userId, role, java.time.Instant.EPOCH);
        }

        for (Permission permission : Permission.values()) {
            assertThat(workspace.can(userId, permission)).as(permission.name()).isEqualTo(role.grants(permission));
        }
        assertThat(workspace.permissionsOf(userId)).isEqualTo(role.permissions());
        assertThat(workspace.canEdit(userId)).isEqualTo(role.grants(Permission.MANAGE_WORKSPACE));
        assertThat(workspace.canDelete(userId)).isEqualTo(role == WorkspaceRole.OWNER);
        assertThat(workspace.can(UUID.randomUUID(), Permission.VIEW)).isFalse();
        assertThat(workspace.permissionsOf(UUID.randomUUID())).isEmpty();
    }
}
