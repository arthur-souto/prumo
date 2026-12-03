import type { Metadata } from "next";
import { dateLocale } from "@/i18n/core";
import { getT } from "@/i18n/server";
import { totalProgress } from "@/lib/home-summary";
import { requireUser } from "@/lib/session";
import { formatDate } from "@/lib/workspace-types";
import { requireWorkspaceOverview } from "@/lib/workspaces";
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
  const overview = await requireWorkspaceOverview();
  const { locale } = await getT();

  const rows: WorkspaceRow[] = overview.map(({ workspace, stories, members }) => ({
    ...workspace,
    createdLabel: formatDate(workspace.createdAt, dateLocale(locale)),
    progress: stories,
    members,
  }));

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
