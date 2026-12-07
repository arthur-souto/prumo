import { Sparkles } from "lucide-react";
import { useT } from "@/i18n/client";
import styles from "./origin.module.css";

/**
 * Marks a change that an AI agent made through MCP, on behalf of the person who owns its token. It sits next to
 * {@link GithubOrigin}: the same shape, a different icon, so the two are told apart at a glance.
 */
export function AgentOrigin({ compact = false, action }: { compact?: boolean; action: "status" | "column" | "change" }) {
  const t = useT();
  const label = t(action === "status" ? "origin.statusByAgent" : action === "column" ? "origin.columnByAgent" : "origin.changeByAgent");

  return (
    <span className={compact ? styles.icon : styles.badge} title={label} {...(compact ? { role: "img", "aria-label": label } : {})}>
      <Sparkles size={compact ? 14 : 12} aria-hidden="true" />
      {compact ? null : <span>{t("origin.viaAgent")}</span>}
    </span>
  );
}
