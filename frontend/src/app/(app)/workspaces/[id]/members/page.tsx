import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { getT } from "@/i18n/server";
import { can } from "@/lib/permissions";
import { requireUser } from "@/lib/session";
import { getWorkspace } from "@/lib/workspaces";
import { MemberInvites } from "../MemberInvites";
import { MembersCard } from "../MembersCard";
import { MembersTable } from "../MembersTable";
import { WorkspaceShell } from "../WorkspaceShell";
import styles from "../workspace.module.css";

type MembersPageProps = {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ refreshed?: string }>;
};

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("nav.members") };
}

/** Who is in the workspace, what each role can do and, for owners and admins, the invites and the role history. */
export default async function MembersPage({ params, searchParams }: MembersPageProps) {
  const { id } = await params;
  const { refreshed } = await searchParams;
  const user = await requireUser(`/workspaces/${id}/members`, refreshed);
  const workspace = await getWorkspace(id);

  if (!workspace) {
    notFound();
  }

  return (
    <WorkspaceShell active="members">
      <div className={styles.grid}>
        <MembersTable workspaceId={workspace.id} workspaceName={workspace.name} userId={user.id} role={workspace.role} />

        <MembersCard role={workspace.role} />

        {can(workspace.permissions, "MANAGE_MEMBERS") ? <MemberInvites workspaceId={workspace.id} /> : null}
      </div>
    </WorkspaceShell>
  );
}
