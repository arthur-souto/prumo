"use client";

import { Plus, Search } from "lucide-react";
import Image from "next/image";
import { useSearchParams } from "next/navigation";
import { useMemo, useState } from "react";
import { useT } from "@/i18n/client";
import { useCreateWorkspace } from "./CreateWorkspace";
import styles from "./home.module.css";
import { WorkspaceCard, type WorkspaceRow } from "./WorkspaceCard";

export function WorkspaceList({ workspaces }: { workspaces: WorkspaceRow[] }) {
  const t = useT();
  const create = useCreateWorkspace();
  const params = useSearchParams();
  const [query, setQuery] = useState(params.get("q") ?? "");

  const [seenParams, setSeenParams] = useState(params);

  if (seenParams !== params) {
    setSeenParams(params);
    setQuery(params.get("q") ?? "");
  }

  const visible = useMemo(() => {
    const term = query.trim().toLowerCase();
    return term
      ? workspaces.filter((workspace) => `${workspace.name} ${workspace.slug}`.toLowerCase().includes(term))
      : workspaces;
  }, [workspaces, query]);

  return (
    <section className={styles.list}>
      <div className={styles.toolbar}>
        <h2 className={styles.sectionTitle}>{t("workspaces.title")}</h2>
        <span className={styles.searchWrap}>
          <Search size={16} aria-hidden="true" className={styles.searchIcon} />
          <input
            className={styles.search}
            type="search"
            placeholder={t("workspaces.searchPlaceholder")}
            aria-label={t("workspaces.searchLabel")}
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </span>
      </div>

      {visible.length === 0 ? (
        <div className={styles.empty} role="status" data-no-match>
          <Image className={styles.emptyArt} src="/illustrations/empty-search.svg" alt="" aria-hidden="true" width={320} height={290} loading="eager" />
          <p className={styles.emptyText}>{t("workspaces.noMatch", { query })}</p>
        </div>
      ) : (
        <ul className={styles.cards}>
          {visible.map((workspace) => (
            <li key={workspace.id}>
              <WorkspaceCard workspace={workspace} />
            </li>
          ))}
          <li>
            <button type="button" className={styles.createCard} onClick={create}>
              <Plus size={20} aria-hidden="true" />
              {t("workspaces.createNew")}
            </button>
          </li>
        </ul>
      )}
    </section>
  );
}
