"use client";

import { useEffect, useRef, useState } from "react";
import { useI18n } from "@/i18n/client";
import { useRealtimeStatus, type RealtimeStatus } from "@/lib/realtime/RealtimeProvider";
import styles from "./presence.module.css";

export type ConnectionState = "connected" | "reconnecting" | "offline";

/** A drop shorter than this shows (and announces) nothing: the indicator only changes when the new state holds. */
export const SHOW_AFTER_MS = 2_000;

/** How the channel's status reads to people: open is connected, trying is reconnecting, given up (or none) is offline. */
export function connectionState(status: RealtimeStatus): ConnectionState {
  if (status === "open") return "connected";
  if (status === "connecting" || status === "reconnecting") return "reconnecting";
  return "offline";
}

/**
 * The state of the workspace's live connection, next to who is online: a dot with "Live" for screen readers when
 * connected, and a visible "Reconnecting…" or "Offline" otherwise. Changes go to a polite status region, but only once
 * the new state held for {@link SHOW_AFTER_MS}, so a short blip neither flickers nor speaks; the first connection is
 * not announced. Before the first connection settles, nothing is shown.
 */
export function ConnectionStatus() {
  const { t } = useI18n();
  const target = connectionState(useRealtimeStatus());
  const [shown, setShown] = useState<ConnectionState | null>(null);
  const [announcement, setAnnouncement] = useState("");
  const previous = useRef<ConnectionState | null>(null);

  useEffect(() => {
    // connected shows at once; anything else only if it lasts
    const timer = setTimeout(() => setShown(target), target === "connected" ? 0 : SHOW_AFTER_MS);
    return () => clearTimeout(timer);
  }, [target]);

  useEffect(() => {
    if (shown === null || shown === previous.current) return;
    if (previous.current !== null) setAnnouncement(t(`connection.announce.${shown}`));
    previous.current = shown;
  }, [shown, t]);

  if (shown === null) return null;

  const label = t(`connection.${shown}`);

  return (
    <span className={styles.connection} data-state={shown} title={label}>
      <span className={styles.dot} aria-hidden="true" />
      <span className={shown === "connected" ? styles.srOnly : styles.connectionLabel}>{label}</span>
      <span role="status" aria-live="polite" className={styles.srOnly}>
        {announcement}
      </span>
    </span>
  );
}
