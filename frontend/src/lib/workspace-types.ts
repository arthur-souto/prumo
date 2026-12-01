import type { Permission } from "./permissions";

export type WorkspaceRole = "OWNER" | "ADMIN" | "MEMBER" | "VIEWER";

export type Workspace = {
  id: string;
  name: string;
  slug: string;
  description: string | null;
  avatarUrl: string | null;
  role: WorkspaceRole;
  /** What the current user may do here, computed by the server from the role. */
  permissions: Permission[];
  memberCount: number;
  createdAt: string;
};

export function formatDate(iso: string, locale: string) {
  return new Date(iso).toLocaleDateString(locale, {
    year: "numeric",
    month: "short",
    day: "numeric",
    timeZone: "UTC",
  });
}
