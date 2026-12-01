import { getT } from "@/i18n/server";
import type { WorkspaceRole } from "@/lib/workspace-types";
import styles from "./members.module.css";

const ROLES: WorkspaceRole[] = ["OWNER", "ADMIN", "MEMBER", "VIEWER"];

/** What each role can do, with the viewer's highlighted. The people themselves are in MembersTable. */
export async function MembersCard({ role }: { role: WorkspaceRole }) {
  const { t } = await getT();

  return (
    <section className={styles.card} aria-labelledby="roles-title">
      <h2 id="roles-title" className={styles.title}>
        {t("members.rolesTitle")}
      </h2>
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
