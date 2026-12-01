import { Avatar } from "@/components/ui/Avatar";
import { Lozenge } from "@/components/ui/Lozenge";
import { getT } from "@/i18n/server";
import type { Member } from "@/lib/board-types";
import type { WorkspaceRole } from "@/lib/workspace-types";
import styles from "./members.module.css";

const ROLES: WorkspaceRole[] = ["OWNER", "ADMIN", "MEMBER"];

type MembersCardProps = {
  members: Member[];
  userId: string;
  role: WorkspaceRole;
};

/** Who is in the workspace and with which role, and what each role can do. Every member sees it. */
export async function MembersCard({ members, userId, role }: MembersCardProps) {
  const { t } = await getT();
  const sorted = [...members].sort((a, b) => ROLES.indexOf(a.role) - ROLES.indexOf(b.role) || a.name.localeCompare(b.name));

  return (
    <section className={styles.card} aria-labelledby="members-title">
      <h2 id="members-title" className={styles.title}>
        {t("members.title", { count: members.length })}
      </h2>
      <ul className={styles.people}>
        {sorted.map((member) => (
          <li key={member.id} className={styles.person}>
            <Avatar name={member.name} seed={member.id} src={member.avatarUrl} size="md" />
            <span className={styles.name}>
              {member.name}
              {member.id === userId ? <span className={styles.you}> {t("members.you")}</span> : null}
            </span>
            <Lozenge tone={member.role === "OWNER" ? "blue" : "neutral"}>{t(`workspaces.roles.${member.role}`)}</Lozenge>
          </li>
        ))}
      </ul>

      <h3 className={styles.subtitle}>{t("members.rolesTitle")}</h3>
      <dl className={styles.roles}>
        {ROLES.map((candidate) => (
          <div key={candidate} className={`${styles.role} ${candidate === role ? styles.mine : ""}`} aria-current={candidate === role ? "true" : undefined}>
            <dt>
              {t(`workspaces.roles.${candidate}`)}
              {candidate === role ? <span className={styles.badge}>{t("members.yourRole")}</span> : null}
            </dt>
            <dd>{t(`members.can.${candidate}`)}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
