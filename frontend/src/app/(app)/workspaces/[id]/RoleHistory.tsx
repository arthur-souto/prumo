"use client";

import { useEffect, useState } from "react";
import { Avatar } from "@/components/ui/Avatar";
import { useI18n } from "@/i18n/client";
import { sendJson } from "@/lib/client";
import type { WorkspaceActivityEntry, WorkspaceRole } from "@/lib/workspace-types";
import styles from "./members.module.css";

type RoleHistoryProps = {
  workspaceId: string;
  /** Changes whenever a role changed here, so the list is loaded again. */
  version: number;
};

/**
 * The recent role changes of the workspace: who changed whose role, from what to what, and when. It is an
 * administrative record, so only people with MANAGE_MEMBERS get this component (and the server refuses everyone else).
 */
export function RoleHistory({ workspaceId, version }: RoleHistoryProps) {
  const { t, locale } = useI18n();
  const [entries, setEntries] = useState<WorkspaceActivityEntry[] | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;

    void sendJson<WorkspaceActivityEntry[]>(`/api/workspaces/${workspaceId}/activity`, "GET").then((result) => {
      if (!active) return;
      setFailed(!result.ok);
      if (result.ok && result.data) setEntries(result.data);
    });

    return () => {
      active = false;
    };
  }, [workspaceId, version]);

  const role = (value: WorkspaceRole | null) => (value ? t(`workspaces.roles.${value}`) : "");
  const when = (value: string) => new Date(value).toLocaleString(locale, { dateStyle: "medium", timeStyle: "short" });

  return (
    <section className={styles.history} aria-labelledby="role-history-title">
      <h3 id="role-history-title" className={styles.historyTitle}>
        {t("members.history.title")}
      </h3>
      {failed && entries === null ? <p className={styles.leaveHint}>{t("members.history.failed")}</p> : null}
      {entries !== null && entries.length === 0 ? <p className={styles.leaveHint}>{t("members.history.empty")}</p> : null}
      {entries !== null && entries.length > 0 ? (
        <ol className={styles.historyList}>
          {entries.map((entry) => (
            <li key={entry.id} className={styles.historyItem}>
              <Avatar name={entry.actorName ?? t("members.history.removed")} seed={entry.actorId ?? undefined} src={entry.actorAvatarUrl} size="sm" />
              <span className={styles.historyText}>
                {t("members.history.roleChanged", {
                  actor: entry.actorName ?? t("members.history.removed"),
                  target: entry.targetName ?? t("members.history.removed"),
                  from: role(entry.from),
                  to: role(entry.to),
                })}
              </span>
              <time className={styles.historyTime} dateTime={entry.createdAt}>
                {when(entry.createdAt)}
              </time>
            </li>
          ))}
        </ol>
      ) : null}
    </section>
  );
}
