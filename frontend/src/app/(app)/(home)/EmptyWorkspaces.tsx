import Image from "next/image";
import { getT } from "@/i18n/server";
import { CreateWorkspaceButton } from "./CreateWorkspace";
import styles from "./home.module.css";

export async function EmptyWorkspaces() {
  const { t } = await getT();

  return (
    <section className={styles.empty}>
      <Image className={styles.emptyArt} src="/illustrations/empty-workspaces.svg" alt="" aria-hidden="true" width={320} height={290} loading="eager" />
      <h1 className={styles.emptyTitle}>{t("workspaces.emptyTitle")}</h1>
      <p className={styles.emptyText}>{t("workspaces.emptyText")}</p>
      <CreateWorkspaceButton />
    </section>
  );
}
