"use client";

import Link from "next/link";
import { Avatar } from "@/components/ui/Avatar";
import { Lozenge } from "@/components/ui/Lozenge";
import { WorkspaceIcon } from "@/components/ui/WorkspaceIcon";
import { useT } from "@/i18n/client";
import { percentDone, type MemberFace, type StoryProgress } from "@/lib/home-summary";
import type { Workspace } from "@/lib/workspace-types";
import styles from "./home.module.css";

export type WorkspaceRow = Workspace & { createdLabel: string; progress: StoryProgress; members: MemberFace[] };

const VISIBLE_FACES = 4;

export function WorkspaceCard({ workspace }: { workspace: WorkspaceRow }) {
  const t = useT();
  const { progress, members } = workspace;
  const percent = percentDone(progress);
  const memberLabel = t("workspaces.memberCount", { count: members.length });

  function progressText() {
    if (progress.total === 0) return t("workspaces.noStories");
    return t("workspaces.progress", { done: progress.done, total: progress.total });
  }

  return (
    <Link href={`/workspaces/${workspace.id}/board`} prefetch={false} className={styles.card}>
      <span className={styles.cardHead}>
        <WorkspaceIcon id={workspace.id} name={workspace.name} src={workspace.avatarUrl} />
        <span className={styles.cardName}>{workspace.name}</span>
        <Lozenge tone={workspace.role === "OWNER" ? "blue" : "neutral"}>{t(`workspaces.roles.${workspace.role}`)}</Lozenge>
      </span>
      <span className={styles.progressBlock}>
        <span className={styles.progressLabel}>{progressText()}</span>
        <span className={styles.progressRow}>
          <span
            className={styles.progress}
            role="progressbar"
            aria-label={t("workspaces.progressLabel", { name: workspace.name })}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={percent}
          >
            <span style={{ width: `${percent}%` }} />
          </span>
          <span className={styles.percent}>{percent}%</span>
        </span>
      </span>
      <span className={styles.cardFoot}>
        <span className={styles.faces} role="img" aria-label={memberLabel}>
          {members.slice(0, VISIBLE_FACES).map((member) => (
            <span key={member.id} className={styles.face} title={member.name}>
              <Avatar name={member.name} seed={member.id} src={member.avatarUrl} size="sm" />
            </span>
          ))}
          {members.length > VISIBLE_FACES ? <span className={styles.more}>+{members.length - VISIBLE_FACES}</span> : null}
        </span>
        <span className={styles.date}>{t("workspaces.createdOn", { date: workspace.createdLabel })}</span>
      </span>
    </Link>
  );
}
