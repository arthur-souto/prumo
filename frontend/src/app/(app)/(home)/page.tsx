import type { Metadata } from "next";
import { dateLocale } from "@/i18n/core";
import { getT } from "@/i18n/server";
import { storyProgress, totalProgress } from "@/lib/home-summary";
import { requireUser } from "@/lib/session";
import { formatDate } from "@/lib/workspace-types";
import { findMembers, getBoard, requireWorkspaces } from "@/lib/workspaces";
import { CreateWorkspaceProvider } from "./CreateWorkspace";
import { EmptyWorkspaces } from "./EmptyWorkspaces";
import styles from "./home.module.css";
import { HomeHero } from "./HomeHero";
import { HomeTips } from "./HomeTips";
import type { WorkspaceRow } from "./WorkspaceCard";
import { WorkspaceList } from "./WorkspaceList";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.workspaces") };
}

type HomeProps = {
  searchParams: Promise<{ refreshed?: string }>;
};

export default async function HomePage({ searchParams }: HomeProps) {
  const { refreshed } = await searchParams;
  const user = await requireUser("/", refreshed);
  const workspaces = await requireWorkspaces();
  const { locale } = await getT();

  const rows: WorkspaceRow[] = await Promise.all(
    workspaces.map(async (workspace) => {
      const [board, members] = await Promise.all([getBoard(workspace.id), findMembers(workspace.id)]);

      return {
        ...workspace,
        createdLabel: formatDate(workspace.createdAt, dateLocale(locale)),
        progress: storyProgress(board),
        members: members?.map(({ id, name, avatarUrl }) => ({ id, name, avatarUrl })) ?? null,
      };
    }),
  );

  return (
    <CreateWorkspaceProvider>
      <div className={styles.home}>
        <div className={styles.page}>
          {rows.length === 0 ? (
            <EmptyWorkspaces />
          ) : (
            <>
              <HomeHero userName={user.name} stories={totalProgress(rows.map((row) => row.progress))} />
              <WorkspaceList workspaces={rows} />
            </>
          )}
          <HomeTips />
        </div>
      </div>
    </CreateWorkspaceProvider>
  );
}
