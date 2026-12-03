import { GitBranch, Keyboard, Link2, Copy } from "lucide-react";
import Link from "next/link";
import { getT } from "@/i18n/server";
import type { TopicId } from "../docs/content";
import styles from "./home.module.css";

const TIPS = [
  { key: "search", topic: "inicio", Icon: Keyboard },
  { key: "markdown", topic: "markdown", Icon: Copy },
  { key: "branch", topic: "github", Icon: GitBranch },
  { key: "invite", topic: "equipe", Icon: Link2 },
] as const satisfies readonly { key: string; topic: TopicId; Icon: typeof Copy }[];

export async function HomeTips() {
  const { t } = await getT();

  return (
    <section className={styles.tips} aria-labelledby="home-tips">
      <div className={styles.toolbar}>
        <h2 id="home-tips" className={styles.sectionTitle}>
          {t("tips.title")}
        </h2>
        <Link href="/docs">{t("tips.all")}</Link>
      </div>
      <ul className={styles.tipList}>
        {TIPS.map(({ key, topic, Icon }) => (
          <li key={key}>
            <Link href={`/docs#${topic}`} className={styles.tip}>
              <Icon size={18} aria-hidden="true" className={styles.tipIcon} />
              <span className={styles.tipTitle}>{t(`tips.${key}.title`)}</span>
              <span className={styles.tipText}>{t(`tips.${key}.text`)}</span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
