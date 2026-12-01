package io.github.arthursouto.prumo.domain.model.workspace;

/**
 * What a member may do in a workspace. Which roles grant each permission is decided only by {@link WorkspaceRole}; the
 * application checks permissions, never roles, so changing the matrix changes the behavior everywhere at once.
 */
public enum Permission {

    /** Read everything in the workspace: board, stories, subtasks, comments, evidence, sprints, members and repositories. */
    VIEW,

    /** Write, edit and delete one's own comments. */
    COMMENT,

    /**
     * Work on the content: create, edit, move and assign stories; create, edit and delete subtasks; upload, link and
     * remove one's own evidence; plan stories into sprints; link stories to repositories, create branches and sync
     * pull requests.
     */
    EDIT_STORIES,

    /** Delete a story. Irreversible: it takes the story's subtasks, comments, history and evidence files with it. */
    DELETE_STORIES,

    /**
     * Manage the workspace itself: name, description and picture, board settings and columns, the sprint lifecycle,
     * GitHub repositories, and removing anyone's evidence.
     */
    MANAGE_WORKSPACE,

    /** Manage people: invites, removing members, changing roles and reading the role-change history. */
    MANAGE_MEMBERS,

    /** Delete the whole workspace. Only its owner. */
    DELETE_WORKSPACE
}
