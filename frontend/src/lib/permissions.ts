/**
 * What the current user may do in a workspace. The server computes the list from the role (`WorkspaceResponse.permissions`)
 * and stays the authority: the interface only hides or disables what the server would refuse, and never compares roles
 * itself, so it cannot drift from the server's matrix.
 */
export const PERMISSIONS = [
  "VIEW",
  "COMMENT",
  "EDIT_STORIES",
  "DELETE_STORIES",
  "MANAGE_WORKSPACE",
  "MANAGE_MEMBERS",
  "DELETE_WORKSPACE",
] as const;

export type Permission = (typeof PERMISSIONS)[number];

/** Whether a permission list grants a permission; an unknown list grants nothing. */
export function can(permissions: readonly string[] | null | undefined, permission: Permission) {
  return permissions?.includes(permission) ?? false;
}
