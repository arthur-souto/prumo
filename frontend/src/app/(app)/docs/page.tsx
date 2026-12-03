import type { Metadata } from "next";
import { Markdown } from "@/components/ui/Markdown";
import { getT } from "@/i18n/server";
import { requireUser } from "@/lib/session";
import { topics } from "./content";
import styles from "./docs.module.css";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.docs") };
}

type DocsPageProps = {
  searchParams: Promise<{ refreshed?: string }>;
};

export default async function DocsPage({ searchParams }: DocsPageProps) {
  const { refreshed } = await searchParams;
  await requireUser("/docs", refreshed);
  const { locale, t } = await getT();

  return (
    <div className={styles.page}>
      <header className={styles.header}>
        <h1 className={styles.title}>{t("docs.title")}</h1>
        <p className={styles.lead}>{t("docs.lead")}</p>
      </header>
      <div className={styles.layout}>
        <nav className={styles.toc} aria-label={t("docs.topics")}>
          <ul>
            {topics[locale].map((topic) => (
              <li key={topic.id}>
                <a href={`#${topic.id}`}>{topic.title}</a>
              </li>
            ))}
          </ul>
        </nav>
        <div className={styles.topics}>
          {topics[locale].map((topic) => (
            <section key={topic.id} id={topic.id} className={styles.topic} aria-labelledby={`${topic.id}-title`}>
              <h2 id={`${topic.id}-title`} className={styles.topicTitle}>
                {topic.title}
              </h2>
              <Markdown>{topic.body}</Markdown>
            </section>
          ))}
        </div>
      </div>
    </div>
  );
}
