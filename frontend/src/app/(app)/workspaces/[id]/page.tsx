import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Lozenge } from "@/components/ui/Lozenge";
import { requireUser } from "@/lib/session";
import { getBoard, getWorkspace } from "@/lib/workspaces";
import { getT } from "@/i18n/server";
import { dateLocale } from "@/i18n/core";
import { formatDate } from "@/lib/workspace-types";
import { can } from "@/lib/permissions";
import { BoardSettings } from "./BoardSettings";
import { MemberInvites } from "./MemberInvites";
import { MembersCard } from "./MembersCard";
import { MembersTable } from "./MembersTable";
import { WorkspaceShell } from "./WorkspaceShell";
import { WorkspaceSettings } from "./WorkspaceSettings";
import styles from "./workspace.module.css";

type WorkspacePageProps = {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ refreshed?: string }>;
};

export async function generateMetadata({ params }: WorkspacePageProps): Promise<Metadata> {
  const workspace = await getWorkspace((await params).id);
  const { t } = await getT();
  return { title: workspace?.name ?? t("meta.workspace") };
}

export default async function WorkspacePage({ params, searchParams }: WorkspacePageProps) {
  const { id } = await params;
  const { refreshed } = await searchParams;
  const user = await requireUser(`/workspaces/${id}`, refreshed);
  const [workspace, board] = await Promise.all([getWorkspace(id), getBoard(id)]);
  const { t, locale } = await getT();

  if (!workspace || !board) {
    notFound();
  }

  return (
    <WorkspaceShell active="workspaceSettings">
        <div className={styles.grid}>
          <section className={styles.card}>
            <h2 className={styles.cardTitle}>{t("workspace.details")}</h2>
            <dl className={styles.list}>
              <dt>{t("workspace.description")}</dt>
              <dd>{workspace.description ?? <span className={styles.muted}>{t("workspace.noDescription")}</span>}</dd>
              <dt>{t("workspace.yourRole")}</dt>
              <dd>
                <Lozenge tone={workspace.role === "OWNER" ? "blue" : "neutral"}>{t(`workspaces.roles.${workspace.role}`)}</Lozenge>
              </dd>
              <dt>{t("workspace.members")}</dt>
              <dd>{workspace.memberCount}</dd>
              <dt>{t("workspace.created")}</dt>
              <dd>{formatDate(workspace.createdAt, dateLocale(locale))}</dd>
            </dl>
          </section>

          <WorkspaceSettings
            id={workspace.id}
            name={workspace.name}
            description={workspace.description}
            avatarUrl={workspace.avatarUrl}
            canEdit={can(workspace.permissions, "MANAGE_WORKSPACE")}
            canDelete={can(workspace.permissions, "DELETE_WORKSPACE")}
          />

          <BoardSettings
            workspaceId={workspace.id}
            keyPrefix={board.keyPrefix}
            automationEnabled={board.automationEnabled}
            consolidateStories={board.consolidateStories}
            hasStories={board.stories.length > 0}
            canEdit={can(workspace.permissions, "MANAGE_WORKSPACE")}
          />

          <MembersTable workspaceId={workspace.id} workspaceName={workspace.name} userId={user.id} role={workspace.role} />

          <MembersCard role={workspace.role} />

          {can(workspace.permissions, "MANAGE_MEMBERS") ? <MemberInvites workspaceId={workspace.id} /> : null}
        </div>
    </WorkspaceShell>
  );
}
