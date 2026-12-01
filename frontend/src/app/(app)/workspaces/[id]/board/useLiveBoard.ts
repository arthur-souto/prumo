"use client";

import { useCallback, useEffect, useRef, useState, type Dispatch, type SetStateAction } from "react";
import { sendJson } from "@/lib/client";
import {
  asBoardEvent,
  BOARD_EVENTS,
  moveStory,
  removeStory,
  sequence,
  setProgress,
  upsertStory,
  type BoardEvent,
  type BoardState,
  type EventActor,
  type StoryChanged,
  type StoryDeleted,
  type StoryMoved,
  type SubtaskChanged,
} from "@/lib/board-events";
import type { BoardSync, Story } from "@/lib/board-types";
import { useRealtime, useRealtimeSession, useRealtimeStatus, useRealtimeTypes, useResumeFrom } from "@/lib/realtime/RealtimeProvider";

/**
 * After the channel has been down this long, the board warns it may be out of date. Shorter drops say nothing: the
 * replay on reconnection catches them up anyway. The warning goes away once the board has caught up.
 */
export const STALE_BOARD_AFTER_MS = 5_000;

/**
 * A tab hidden for this long reads the board again when it is shown: browsers throttle or freeze background tabs, so
 * what it missed is not worth trusting to the stream alone. Shorter absences keep applying events as they come.
 */
export const HIDDEN_RELOAD_AFTER_MS = 60_000;

/** What the server says when a stream opens: where the workspace stands, and whether the tab must reload. */
type WorkspaceSync = { epoch: string; version: number; resync: boolean; replayed: number };

export type Highlight = "changed" | "appeared";

type LiveBoardOptions = {
  base: string;
  /** The position of the board the page started with (`sync` of the board response). */
  initialSync: BoardSync | null | undefined;
  setBoard: Dispatch<SetStateAction<BoardState>>;
  /** Reads the whole board again and answers its new position; undefined when it failed. */
  reload: () => Promise<BoardSync | null | undefined>;
  /** True while a card is being dragged: events wait until it is dropped. */
  dragging: boolean;
  /** Reads the board as it is now, to tell whether an own move still needs applying. */
  current: () => BoardState;
  onStoryDeleted: (storyId: string, actor: EventActor) => void;
  onHighlight: (storyId: string, kind: Highlight) => void;
};

/**
 * Applies the live board's events (docs/cowork.md, "Quadro ao vivo") to the board.
 *
 * - **Order.** It keeps the epoch and the last version applied. The next version is applied; an old one is dropped; a
 *   gap or another epoch reloads the whole board, which brings the new position. Events that arrive while reloading
 *   wait and are then sorted out against the new position.
 * - **Echo.** Events caused by this tab (their `origin` is this tab's session) are already on screen and are skipped,
 *   so the card that was just dragged does not jump or flicker. The exception is a move this tab did not make itself
 *   (a story the server moved to Done when its last subtask was finished here).
 * - **Drag.** While a card is being dragged, events wait and are applied on drop, so no card moves under the pointer.
 * - **Reconnection.** Every connection carries the board's position, and the server replays what the tab missed right
 *   after `workspace.sync`; those events go through the same order rules. When it cannot (a restart, too many missed,
 *   the buffer no longer has them), `workspace.sync` comes with `resync` and the whole board is read again.
 * - **Hidden tabs.** A hidden tab keeps applying events. When it is shown again after {@link HIDDEN_RELOAD_AFTER_MS}, it
 *   reads the whole board once.
 * - **Stale.** When a channel that was open stays down for {@link STALE_BOARD_AFTER_MS}, `stale` turns on, until the
 *   next connection's `workspace.sync` has been applied (its replay, or its reload when it succeeds).
 * - **Created and updated stories** are fetched once (`GET .../stories/{key}`) and kept only if not older than what
 *   the board has. Moves, deletions and subtask progress need no request.
 */
export function useLiveBoard({ base, initialSync, setBoard, reload, dragging, current, onStoryDeleted, onHighlight }: LiveBoardOptions) {
  const session = useRealtimeSession();
  const position = useRef<BoardSync | null>(initialSync ?? null);
  const waiting = useRef<BoardEvent[]>([]);
  const reloading = useRef<Promise<boolean> | null>(null);
  const duringReload = useRef<BoardEvent[]>([]);
  const draggingRef = useRef(dragging);
  const callbacks = useRef({ setBoard, reload, current, onStoryDeleted, onHighlight });

  useEffect(() => {
    callbacks.current = { setBoard, reload, current, onStoryDeleted, onHighlight };
  });

  const fetchStory = useCallback(
    async (key: string, kind: "created" | "updated") => {
      const result = await sendJson<Story>(`${base}/stories/${encodeURIComponent(key)}`, "GET");
      if (!result.ok || !result.data) return;
      const story = result.data;
      callbacks.current.setBoard((state) => upsertStory(state, story));
      callbacks.current.onHighlight(story.id, kind === "created" ? "appeared" : "changed");
    },
    [base],
  );

  /** Reads the whole board again (once, however many ask while it runs); true when it worked. */
  const resync = useCallback(() => {
    reloading.current ??= (async () => {
      const sync = await callbacks.current.reload();
      // a failed reload leaves no position: the next event tries again
      position.current = sync ?? null;
      reloading.current = null;
      const pending = duringReload.current.splice(0);
      if (sync) pending.forEach((event) => receiveRef.current(event));
      return Boolean(sync);
    })();
    return reloading.current;
  }, []);

  const effect = useCallback(
    (event: BoardEvent) => {
      const { setBoard: set, onStoryDeleted: deleted, onHighlight: highlight } = callbacks.current;

      switch (event.type) {
        case "story.moved": {
          const moved = event.payload as StoryMoved;
          set((state) => moveStory(state, moved));
          highlight(moved.storyId, "changed");
          break;
        }
        case "story.deleted": {
          const { storyId } = event.payload as StoryDeleted;
          set((state) => removeStory(state, storyId));
          deleted(storyId, event.actor);
          break;
        }
        case "story.created":
        case "story.updated":
          void fetchStory((event.payload as StoryChanged).key, event.type === "story.created" ? "created" : "updated");
          break;
        case "subtask.created":
        case "subtask.updated":
        case "subtask.deleted": {
          const { storyId, progress } = event.payload as SubtaskChanged;
          set((state) => setProgress(state, storyId, progress));
          break;
        }
        case "board.changed":
          void resync();
          break;
        default:
          // comments: the open story's comments list follows them itself
          break;
      }
    },
    [fetchStory, resync],
  );

  const receive = useCallback(
    (event: BoardEvent) => {
      if (reloading.current) {
        duringReload.current.push(event);
        return;
      }

      const verdict = sequence(position.current, event);
      if (verdict === "drop") return;
      if (verdict === "reload") {
        void resync();
        return;
      }

      position.current = { epoch: event.epoch, version: event.version };

      if (session !== null && event.origin === session && !ownMoveNotShown(event, callbacks.current.current())) return;

      if (draggingRef.current) {
        waiting.current.push(event);
      } else {
        effect(event);
      }
    },
    [session, effect, resync],
  );

  const receiveRef = useRef(receive);
  useEffect(() => {
    receiveRef.current = receive;
  });

  useEffect(() => {
    draggingRef.current = dragging;
    if (!dragging) waiting.current.splice(0).forEach(effect);
  }, [dragging, effect]);

  // a reload in progress has no position yet: the stream then opens without one, and the reload's catches up
  useResumeFrom(() => (reloading.current ? null : position.current));

  useEffect(() => {
    let hiddenAt: number | null = document.hidden ? Date.now() : null;

    function onVisibility() {
      if (document.hidden) {
        hiddenAt = Date.now();
        return;
      }
      const away = hiddenAt === null ? 0 : Date.now() - hiddenAt;
      hiddenAt = null;
      if (away >= HIDDEN_RELOAD_AFTER_MS) void resync();
    }

    document.addEventListener("visibilitychange", onVisibility);
    return () => document.removeEventListener("visibilitychange", onVisibility);
  }, [resync]);

  const status = useRealtimeStatus();
  const [stale, setStale] = useState(false);
  const wasOpen = useRef(false);

  useEffect(() => {
    if (status === "open") {
      wasOpen.current = true;
      return;
    }
    // a channel that never opened is not a board falling behind: the board works without it, as before
    if (!wasOpen.current) return;
    const timer = setTimeout(() => setStale(true), STALE_BOARD_AFTER_MS);
    return () => clearTimeout(timer);
  }, [status]);

  useRealtime<WorkspaceSync>("workspace.sync", (sync) => {
    // without a position (the board never had one, or its last reload failed) there is nothing to replay against
    if (sync.resync || position.current === null) {
      void resync().then((ok) => {
        if (ok) setStale(false);
      });
    } else {
      // the replayed events follow on the stream and are applied as they come
      setStale(false);
    }
  });

  useRealtimeTypes(BOARD_EVENTS, (message) => {
    const event = asBoardEvent(message);
    if (event) receiveRef.current(event);
  });

  /** After a reload done by the page itself: events up to this position are in the board it read. */
  const resetPosition = useCallback((sync: BoardSync | null | undefined) => {
    position.current = sync ?? null;
  }, []);

  return { resetPosition, stale };
}

/** A move made by this tab's request but not by its hands, such as a story the server moved to Done. */
function ownMoveNotShown(event: BoardEvent, state: BoardState) {
  if (event.type !== "story.moved") return false;
  const moved = event.payload as StoryMoved;
  const story = state.stories[moved.storyId];
  return story !== undefined && story.columnId !== moved.columnId && !(state.layout[moved.columnId] ?? []).includes(moved.storyId);
}
