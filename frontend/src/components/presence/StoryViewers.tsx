"use client";

import { Eye } from "lucide-react";
import { Avatar } from "@/components/ui/Avatar";
import { useI18n } from "@/i18n/client";
import { usePresence } from "@/lib/realtime/presence";
import { listNames } from "./names";
import styles from "./presence.module.css";

/** Names written out before the rest becomes "and N more". */
const MAX_NAMES = 3;

function useViewers(storyKey: string) {
  const { t, locale } = useI18n();
  const viewers = usePresence().viewersOf(storyKey);
  const names = viewers.slice(0, MAX_NAMES).map((viewer) => viewer.name);
  if (viewers.length > MAX_NAMES) names.push(t("presence.andMore", { count: viewers.length - MAX_NAMES }));
  return { t, viewers, names: listNames(names, locale) };
}

/** On a story card: an eye and the faces of whoever else has the story open. Nothing when nobody does. */
export function CardViewers({ storyKey }: { storyKey: string }) {
  const { t, viewers, names } = useViewers(storyKey);
  if (viewers.length === 0) return null;
  const label = t(viewers.length === 1 ? "presence.viewingOne" : "presence.viewingMany", { names });

  return (
    <span className={styles.cardViewers} role="img" aria-label={label} title={label}>
      <Eye size={12} aria-hidden="true" />
      <span className={styles.stack} aria-hidden="true">
        {viewers.slice(0, 2).map((viewer) => (
          <span key={viewer.userId} className={styles.mini}>
            <Avatar name={viewer.name} seed={viewer.userId} src={viewer.avatarUrl} size="sm" />
          </span>
        ))}
      </span>
    </span>
  );
}

/** In the open story: "Ana is also viewing this story". Nothing when nobody else has it open. */
export function AlsoViewing({ storyKey }: { storyKey: string }) {
  const { t, viewers, names } = useViewers(storyKey);
  if (viewers.length === 0) return null;

  return (
    <p className={styles.alsoViewing} role="status">
      <span className={styles.stack} aria-hidden="true">
        {viewers.slice(0, MAX_NAMES).map((viewer) => (
          <span key={viewer.userId} className={styles.person}>
            <Avatar name={viewer.name} seed={viewer.userId} src={viewer.avatarUrl} size="sm" />
          </span>
        ))}
      </span>
      {t(viewers.length === 1 ? "presence.alsoViewingOne" : "presence.alsoViewingMany", { names })}
    </p>
  );
}
