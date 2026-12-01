"use client";

import { Pencil } from "lucide-react";
import { useI18n } from "@/i18n/client";
import { usePresence, type EditingField } from "@/lib/realtime/presence";
import { listNames } from "./names";
import styles from "./presence.module.css";

/** Names written out before the rest becomes "and N more". */
const MAX_NAMES = 3;

/**
 * "Ana is editing the description" above a field of the open story, while someone else is typing in it. Nothing when
 * nobody is. It is a notice, not a lock: both can still type, and saving goes through the merge (docs/cowork.md).
 */
export function EditingNotice({ storyKey, field }: { storyKey: string; field: EditingField }) {
  const { t, locale } = useI18n();
  const editors = usePresence().editorsOf(storyKey, field);
  if (editors.length === 0) return null;

  const names = editors.slice(0, MAX_NAMES).map((editor) => editor.name);
  if (editors.length > MAX_NAMES) names.push(t("presence.andMore", { count: editors.length - MAX_NAMES }));

  return (
    <p className={styles.editing} role="status">
      <Pencil size={14} aria-hidden="true" />
      {t(editors.length === 1 ? "presence.editingOne" : "presence.editingMany", {
        names: listNames(names, locale),
        field: t(`presence.fields.${field}`),
      })}
    </p>
  );
}
