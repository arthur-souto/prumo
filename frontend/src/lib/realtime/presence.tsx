"use client";

import { useSearchParams } from "next/navigation";
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { useRealtime, useRealtimeSession, useRealtimeStatus } from "./RealtimeProvider";

/** Someone else online in the workspace, and the keys of the stories they have open in any tab. */
export type PresenceMember = { userId: string; name: string; avatarUrl: string | null; viewing: string[] };

type PresenceValue = {
  /** Everyone else online, sorted by name. Never includes the current user. */
  others: PresenceMember[];
  /** Who else has this story open. */
  viewersOf: (storyKey: string) => PresenceMember[];
};

const EMPTY: PresenceValue = { others: [], viewersOf: () => [] };
const PresenceContext = createContext<PresenceValue>(EMPTY);

/** How often this tab tells the server it is still open; the server's presence timeout must stay well above it. */
export const HEARTBEAT_INTERVAL_MS = 10_000;
/** A tab hidden for this long counts as away: it stops its heartbeat until it is visible again. */
export const HIDDEN_AWAY_AFTER_MS = 2 * 60_000;
/** While the channel keeps failing for this long, what we last knew is too old to show. */
export const STALE_AFTER_MS = 30_000;

const STORY_KEY = /^[A-Za-z][A-Za-z0-9]{1,9}-\d{1,12}$/;

function byName(a: PresenceMember, b: PresenceMember) {
  return a.name.localeCompare(b.name, undefined, { sensitivity: "base" });
}

function member(payload: unknown): PresenceMember | null {
  const value = payload as Partial<PresenceMember> | null;
  if (!value || typeof value.userId !== "string" || typeof value.name !== "string") return null;
  return {
    userId: value.userId,
    name: value.name,
    avatarUrl: typeof value.avatarUrl === "string" ? value.avatarUrl : null,
    viewing: Array.isArray(value.viewing) ? value.viewing.filter((key): key is string => typeof key === "string") : [],
  };
}

/**
 * Who else is online in the workspace (Cowork presence), from the real-time channel: replaced by every snapshot, then
 * kept up to date by the joined, left and viewing messages. Also sends this tab's heartbeat: every 10 s, at once when
 * the open story (the `story` search parameter, as in useStoryParam) changes, when the channel (re)opens and when the
 * tab becomes visible again. A tab hidden for two minutes counts as away and stops its heartbeat, so the person leaves
 * for the others on a predictable schedule instead of whenever the browser throttles background timers; it is back the
 * moment the tab is visible. Without a channel it shows nobody and never fails.
 */
export function PresenceProvider({ workspaceId, children }: { workspaceId: string; children: ReactNode }) {
  const [others, setOthers] = useState<PresenceMember[]>([]);
  const status = useRealtimeStatus();
  const sessionId = useRealtimeSession();
  const param = useSearchParams().get("story");
  const storyKey = param && STORY_KEY.test(param) ? param.toUpperCase() : null;
  const latest = useRef({ storyKey, sessionId });

  useRealtime("presence.snapshot", (payload) => {
    const members = (payload as { members?: unknown[] } | null)?.members;
    setOthers((Array.isArray(members) ? members : []).map(member).filter((value): value is PresenceMember => value !== null).sort(byName));
  });

  useRealtime("presence.joined", (payload) => {
    const joined = member(payload);
    if (!joined) return;
    setOthers((current) => [...current.filter((other) => other.userId !== joined.userId), joined].sort(byName));
  });

  useRealtime("presence.left", (payload) => {
    const userId = (payload as { userId?: unknown } | null)?.userId;
    setOthers((current) => current.filter((other) => other.userId !== userId));
  });

  useRealtime("presence.viewing", (payload) => {
    const value = payload as { userId?: unknown; viewing?: unknown } | null;
    const viewing = Array.isArray(value?.viewing) ? value.viewing.filter((key): key is string => typeof key === "string") : [];
    setOthers((current) => current.map((other) => (other.userId === value?.userId ? { ...other, viewing } : other)));
  });

  /* A channel that stopped for good, or keeps failing, no longer says who is online. */
  useEffect(() => {
    if (status === "closed") {
      setOthers([]);
      return;
    }
    if (status !== "reconnecting") return;
    const timer = setTimeout(() => setOthers([]), STALE_AFTER_MS);
    return () => clearTimeout(timer);
  }, [status]);

  const beat = useCallback(() => {
    const { storyKey: key, sessionId: session } = latest.current;
    if (!session) return;
    void fetch(`/api/workspaces/${encodeURIComponent(workspaceId)}/presence/heartbeat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ sessionId: session, storyKey: key }),
    }).catch(() => undefined);
  }, [workspaceId]);

  const [away, setAway] = useState(false);
  const live = status !== "closed" && status !== "idle";
  const active = live && !away;
  const open = status === "open";

  useEffect(() => {
    latest.current = { storyKey, sessionId };
  });

  /* Every 10 s, and at once on (re)start: a new story, or the channel just opened (a reconnect re-registers the tab). */
  useEffect(() => {
    if (!active) return;
    beat();
    const timer = setInterval(beat, HEARTBEAT_INTERVAL_MS);
    return () => clearInterval(timer);
  }, [active, beat, storyKey, open]);

  /* Visible again: back at once. Hidden for a while: away. */
  useEffect(() => {
    if (!live) return;
    let timer: ReturnType<typeof setTimeout> | undefined;
    function onVisibility() {
      clearTimeout(timer);
      if (document.visibilityState === "visible") {
        setAway(false);
        beat();
      } else {
        timer = setTimeout(() => setAway(true), HIDDEN_AWAY_AFTER_MS);
      }
    }
    if (document.visibilityState === "hidden") onVisibility();
    document.addEventListener("visibilitychange", onVisibility);
    return () => {
      clearTimeout(timer);
      document.removeEventListener("visibilitychange", onVisibility);
    };
  }, [live, beat]);

  const value = useMemo<PresenceValue>(
    () => ({
      others,
      viewersOf: (key) => {
        const wanted = key.toUpperCase();
        return others.filter((other) => other.viewing.includes(wanted));
      },
    }),
    [others],
  );

  return <PresenceContext.Provider value={value}>{children}</PresenceContext.Provider>;
}

/** Who else is online, and who else has a given story open. Outside a workspace, nobody. */
export function usePresence() {
  return useContext(PresenceContext);
}
