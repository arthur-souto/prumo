"use client";

import { Avatar } from "@/components/ui/Avatar";
import { Tooltip } from "@/components/ui/Tooltip";
import { useI18n } from "@/i18n/client";
import { usePresence } from "@/lib/realtime/presence";
import { listNames } from "./names";
import styles from "./presence.module.css";

/** Avatars shown before the rest are folded into "+N". */
export const MAX_AVATARS = 5;

/**
 * Who else is online in the workspace: up to five avatars, each with the name in a tooltip, then "+N" with the other
 * names. Renders nothing when nobody else is online.
 */
export function PresenceAvatars() {
  const { t, locale } = useI18n();
  const { others } = usePresence();

  if (others.length === 0) return null;

  const shown = others.slice(0, MAX_AVATARS);
  const rest = others.slice(MAX_AVATARS);
  const restNames = listNames(
    rest.map((person) => person.name),
    locale,
  );

  return (
    <div
      className={styles.group}
      role="group"
      aria-label={t("presence.online", { count: others.length, names: listNames(others.map((person) => person.name), locale) })}
    >
      <ul className={styles.stack}>
        {shown.map((person) => (
          <li key={person.userId}>
            <Tooltip content={person.name}>
              <span className={styles.person} tabIndex={0}>
                <Avatar name={person.name} seed={person.userId} src={person.avatarUrl} size="sm" />
              </span>
            </Tooltip>
          </li>
        ))}
        {rest.length > 0 ? (
          <li>
            <Tooltip content={restNames}>
              <span className={styles.more} tabIndex={0} role="img" aria-label={t("presence.moreLabel", { count: rest.length, names: restNames })}>
                {t("presence.more", { count: rest.length })}
              </span>
            </Tooltip>
          </li>
        ) : null}
      </ul>
    </div>
  );
}
