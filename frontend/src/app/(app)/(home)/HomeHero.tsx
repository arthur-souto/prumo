import Image from "next/image";
import { getT } from "@/i18n/server";
import type { StoryProgress } from "@/lib/home-summary";
import { CreateWorkspaceButton } from "./CreateWorkspace";
import styles from "./home.module.css";

type HomeHeroProps = {
  userName: string;
  stories: StoryProgress | null;
};

export async function HomeHero({ userName, stories }: HomeHeroProps) {
  const { t } = await getT();
  const [firstName] = userName.trim().split(/\s+/);

  function summary() {
    if (!stories) return t("workspaces.summaryUnavailable");
    if (stories.total === 0) return t("workspaces.summaryEmpty");
    return t("workspaces.summary", { done: stories.done, total: stories.total, open: stories.total - stories.done });
  }

  return (
    <>
      <div className={styles.grid} aria-hidden="true" />
      <div className={styles.art} aria-hidden="true">
        <Image src="/illustrations/hero.svg" alt="" width={640} height={590} loading="eager" />
      </div>
      <header className={styles.hero}>
        <h1 className={styles.greeting}>{t("workspaces.greeting", { name: firstName })}</h1>
        <p className={styles.summary}>{summary()}</p>
        <CreateWorkspaceButton />
      </header>
    </>
  );
}
