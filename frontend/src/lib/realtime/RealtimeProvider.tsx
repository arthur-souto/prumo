"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { backoffDelay } from "./backoff";
import { setOriginSession } from "./origin";
import { readEvents, type RealtimeMessage } from "./sse";

/**
 * - `connecting`: the first attempt is under way;
 * - `open`: the snapshot arrived and messages are flowing;
 * - `reconnecting`: the stream dropped (or never opened) and another attempt is scheduled;
 * - `closed`: the server refused for good (403, 404, or 401 even after renewing the session); no more attempts;
 * - `idle`: no workspace, so no channel.
 */
export type RealtimeStatus = "idle" | "connecting" | "open" | "reconnecting" | "closed";

type Handler = (payload: unknown, message: RealtimeMessage) => void;

/** Where the page's live data stands: sent on every (re)connection, so the server replays what the tab missed. */
export type ResumePosition = { epoch: string; version: number };
type ResumeFrom = () => ResumePosition | null;

type RealtimeContextValue = {
  status: RealtimeStatus;
  /** Identifies this tab on the channel; heartbeats and changes send it too. */
  sessionId: string;
  /** The person signed in, when the shell knows it. */
  userId: string | null;
  subscribe: (type: string, handler: Handler) => () => void;
  /** Registers what to resume from on the next connections (the live board); null stops it. */
  resumeFrom: (getter: ResumeFrom | null) => void;
};

const RealtimeContext = createContext<RealtimeContextValue | null>(null);

/** A stream that stayed open this long counts as a success: the next drop starts the backoff over. */
export const STABLE_AFTER_MS = 10_000;

function newSessionId() {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? crypto.randomUUID()
    : "xxxxxxxx-xxxx-4xxx-8xxx-xxxxxxxxxxxx".replace(/x/g, () => Math.floor(Math.random() * 16).toString(16));
}

function sleep(ms: number, signal: AbortSignal) {
  return new Promise<void>((resolve) => {
    const timer = setTimeout(resolve, ms);
    signal.addEventListener("abort", () => {
      clearTimeout(timer);
      resolve();
    });
  });
}

/**
 * Keeps one connection to the workspace's real-time channel (Cowork) for this tab, through the Next route handler that
 * adds the session cookie's token. It reconnects by itself with exponential backoff and jitter; every connection starts
 * with a snapshot of presence, and, when a page registered where its data stands ({@link useResumeFrom}), the server
 * replays the live board's events the tab missed after it (or tells it to resync). A 401 is retried once at once (the request goes through the proxy,
 * which renews the session); 403 and 404 stop for good.
 *
 * Progressive enhancement: if the channel never works, nothing breaks; the page just has no live data. Only the
 * status is exposed; showing it is up to the screens.
 */
export function RealtimeProvider({ workspaceId, userId = null, children }: { workspaceId: string; userId?: string | null; children: ReactNode }) {
  const [status, setStatus] = useState<RealtimeStatus>("connecting");
  const [sessionId] = useState(newSessionId);
  const handlers = useRef(new Map<string, Set<Handler>>());
  const resume = useRef<ResumeFrom | null>(null);
  const resumeFrom = useCallback((getter: ResumeFrom | null) => {
    resume.current = getter;
  }, []);

  useEffect(() => {
    // changes made from this tab carry its id, so the events they cause can be told apart (live board)
    setOriginSession(sessionId);
    return () => setOriginSession(null);
  }, [sessionId]);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    const base = `/api/workspaces/${encodeURIComponent(workspaceId)}/realtime?sessionId=${sessionId}`;

    function url() {
      const from = resume.current?.() ?? null;
      return from ? `${base}&epoch=${encodeURIComponent(from.epoch)}&since=${from.version}` : base;
    }

    function deliver(message: RealtimeMessage) {
      for (const handler of handlers.current.get(message.type) ?? []) {
        try {
          handler(message.payload, message);
        } catch {
          /* one broken handler must not stop the others or the stream */
        }
      }
    }

    async function run() {
      let attempt = 0;
      let renewed = false;

      while (!signal.aborted) {
        const openedAt = Date.now();
        const response = await fetch(url(), { headers: { Accept: "text/event-stream" }, cache: "no-store", signal }).catch(() => null);
        if (signal.aborted) return;

        if (response?.status === 401 && !renewed) {
          renewed = true;
          continue;
        }

        if (response && [401, 403, 404].includes(response.status)) {
          setStatus("closed");
          return;
        }

        if (response?.ok && response.body) {
          renewed = false;
          await readEvents(response.body, (message) => {
            if (message.type === "presence.snapshot") setStatus("open");
            deliver(message);
          }).catch(() => undefined);
          if (signal.aborted) return;
          if (Date.now() - openedAt >= STABLE_AFTER_MS) attempt = 0;
        }

        setStatus("reconnecting");
        await sleep(backoffDelay(attempt), signal);
        attempt += 1;
      }
    }

    void run();
    return () => controller.abort();
  }, [workspaceId, sessionId]);

  const value = useMemo<RealtimeContextValue>(
    () => ({
      status,
      sessionId,
      userId,
      subscribe(type, handler) {
        const set = handlers.current.get(type) ?? new Set<Handler>();
        set.add(handler);
        handlers.current.set(type, set);
        return () => {
          set.delete(handler);
        };
      },
      resumeFrom,
    }),
    [status, sessionId, userId, resumeFrom],
  );

  return <RealtimeContext.Provider value={value}>{children}</RealtimeContext.Provider>;
}

/**
 * Calls `handler` with the payload of every message of `type`, and the whole message (for the live board's header).
 * Outside a workspace, does nothing.
 */
export function useRealtime<T = unknown>(type: string, handler: (payload: T, message: RealtimeMessage) => void) {
  const context = useContext(RealtimeContext);
  const latest = useRef(handler);

  useEffect(() => {
    latest.current = handler;
  });

  const subscribe = context?.subscribe;

  useEffect(() => {
    if (!subscribe) return;
    return subscribe(type, (payload, message) => latest.current(payload as T, message));
  }, [subscribe, type]);
}

/** Like `useRealtime`, for several types with one handler (they keep the order they arrived in). */
export function useRealtimeTypes(types: readonly string[], handler: (message: RealtimeMessage) => void) {
  const context = useContext(RealtimeContext);
  const latest = useRef(handler);

  useEffect(() => {
    latest.current = handler;
  });

  const subscribe = context?.subscribe;
  const key = types.join(",");

  useEffect(() => {
    if (!subscribe) return;
    const unsubscribe = key.split(",").map((type) => subscribe(type, (_payload, message) => latest.current(message)));
    return () => unsubscribe.forEach((stop) => stop());
  }, [subscribe, key]);
}

/**
 * Tells the channel where this page's live data stands, so a reconnection replays what was missed. The getter is read
 * at each connection; it is dropped when the page goes away.
 */
export function useResumeFrom(getter: ResumeFrom) {
  const register = useContext(RealtimeContext)?.resumeFrom;
  const latest = useRef(getter);

  useEffect(() => {
    latest.current = getter;
  });

  useEffect(() => {
    if (!register) return;
    register(() => latest.current());
    return () => register(null);
  }, [register]);
}

/** The state of the channel, for an indicator. */
export function useRealtimeStatus(): RealtimeStatus {
  return useContext(RealtimeContext)?.status ?? "idle";
}

/** The person signed in, or null when unknown (outside a workspace). */
export function useRealtimeUser(): string | null {
  return useContext(RealtimeContext)?.userId ?? null;
}

/** This tab's id on the channel, or null outside a workspace. */
export function useRealtimeSession(): string | null {
  return useContext(RealtimeContext)?.sessionId ?? null;
}
