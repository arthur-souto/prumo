import type { Metadata } from "next";
import { getT } from "@/i18n/server";
import { requireUser } from "@/lib/session";
import { getMcpOverview } from "@/lib/workspaces";
import shared from "../workspaces/[id]/workspace.module.css";
import styles from "./agents.module.css";
import { AgentsView } from "./AgentsView";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.agents") };
}

type AgentsPageProps = {
  searchParams: Promise<{ refreshed?: string }>;
};

export default async function AgentsPage({ searchParams }: AgentsPageProps) {
  const { refreshed } = await searchParams;
  await requireUser("/agents", refreshed);
  const overview = await getMcpOverview();
  const { t } = await getT();

  return (
    <div className={styles.page}>
      <h1 className={styles.title}>{t("mcp.title")}</h1>
      <p className={shared.muted}>{t("mcp.lead")}</p>
      <AgentsView overview={overview} />
    </div>
  );
}
