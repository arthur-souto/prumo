import type { Layout } from "./board-utils";
import type { BoardSync, ChangeSource, Comment, Story, SubtaskProgress } from "./board-types";

/**
 * The live board's events (docs/cowork.md, "Quadro ao vivo") and the pure functions that apply them. Nothing here
 * talks to the network or to React: `useLiveBoard` decides when to call them.
 */

export type EventActor = { userId: string | null; source: ChangeSource };

export type BoardEvent<P = unknown> = {
  type: string;
  epoch: string;
  version: number;
  at: string;
  /** The tab whose change caused the event; null for GitHub's. */
  origin: string | null;
  actor: EventActor;
  payload: P;
};

export type StoryChanged = { storyId: string; key: string; changed: string[]; version?: number };
export type StoryMoved = {
  storyId: string;
  key: string;
  fromColumnId: string;
  columnId: string;
  /** The story right above it after the move; null means the top of the column. */
  afterStoryId: string | null;
  columnSource: ChangeSource;
  version?: number;
};
export type StoryDeleted = { storyId: string; key: string };
export type SubtaskChanged = {
  subtaskId: string;
  key: string;
  storyId: string;
  storyKey: string;
  changed: string[];
  progress: SubtaskProgress;
};
/** `comment` is absent on deletion, and when the comment was too large to send (fetch the list then). */
export type CommentChanged = {
  commentId: string;
  storyKey: string;
  subtaskKey: string | null;
  comment: Omit<Comment, "mine"> | null;
};
export type BoardChanged = { reason: string };

export const STORY_EVENTS = ["story.created", "story.updated", "story.moved", "story.deleted"] as const;
export const SUBTASK_EVENTS = ["subtask.created", "subtask.updated", "subtask.deleted"] as const;
export const COMMENT_EVENTS = ["comment.created", "comment.updated", "comment.deleted"] as const;
export const BOARD_EVENTS = [...STORY_EVENTS, ...SUBTASK_EVENTS, ...COMMENT_EVENTS, "board.changed"] as const;

/** The message as a board event, or null when it does not carry the header (an older server, a broken message). */
export function asBoardEvent(message: unknown): BoardEvent | null {
  const value = message as Partial<BoardEvent> | null;
  if (
    !value ||
    typeof value.type !== "string" ||
    typeof value.epoch !== "string" ||
    typeof value.version !== "number" ||
    !Number.isSafeInteger(value.version) ||
    value.version < 1 ||
    typeof value.payload !== "object" ||
    value.payload === null
  ) {
    return null;
  }
  const actor = value.actor && typeof value.actor === "object" ? value.actor : { userId: null, source: "USER" as const };
  return {
    type: value.type,
    epoch: value.epoch,
    version: value.version,
    at: typeof value.at === "string" ? value.at : "",
    origin: typeof value.origin === "string" ? value.origin : null,
    actor: { userId: typeof actor.userId === "string" ? actor.userId : null, source: actor.source === "GITHUB" || actor.source === "AGENT" ? actor.source : "USER" },
    payload: value.payload,
  };
}

export type Verdict = "apply" | "drop" | "reload";

/**
 * Where an event stands against what the board already reflects:
 * - another epoch (the server restarted), or no position at all: reload the board;
 * - a version already reflected: drop it (a duplicate, or one the board read already covers);
 * - the next version: apply it;
 * - a gap: something was missed, reload.
 */
export function sequence(position: BoardSync | null | undefined, event: Pick<BoardEvent, "epoch" | "version">): Verdict {
  if (!position || position.epoch !== event.epoch) return "reload";
  if (event.version <= position.version) return "drop";
  if (event.version === position.version + 1) return "apply";
  return "reload";
}

export type BoardState = { stories: Record<string, Story>; layout: Layout };

function without(layout: Layout, storyId: string): Layout {
  const next: Layout = {};
  for (const [columnId, ids] of Object.entries(layout)) {
    next[columnId] = ids.includes(storyId) ? ids.filter((id) => id !== storyId) : ids;
  }
  return next;
}

function columnOf(layout: Layout, storyId: string) {
  return Object.keys(layout).find((columnId) => layout[columnId].includes(storyId));
}

/** Puts the card right below `afterStoryId` (at the top when null, at the end when that card is not in the column). */
export function moveStory(state: BoardState, event: StoryMoved): BoardState {
  const story = state.stories[event.storyId];
  if (!story) return state;

  const layout = without(state.layout, event.storyId);
  const target = layout[event.columnId] ?? [];
  const index = event.afterStoryId === null ? 0 : target.indexOf(event.afterStoryId) + 1 || target.length;
  layout[event.columnId] = [...target.slice(0, index), event.storyId, ...target.slice(index)];

  return {
    stories: {
      ...state.stories,
      [story.id]: { ...story, columnId: event.columnId, columnSource: event.columnSource, version: event.version ?? story.version },
    },
    layout,
  };
}

export function removeStory(state: BoardState, storyId: string): BoardState {
  if (!state.stories[storyId] && !columnOf(state.layout, storyId)) return state;

  const stories = { ...state.stories };
  delete stories[storyId];
  return { stories, layout: without(state.layout, storyId) };
}

/**
 * A story fetched after `story.created` or `story.updated`. It replaces the one on the board unless that one is newer
 * (a slower fetch must not undo a later change): newer by the story's own `version` when both have one, otherwise by
 * `updatedAt`. A new card goes to the end of its column; a card already in its
 * column stays where it is; one that the fetched story places in another column moves to the end of that column.
 */
export function upsertStory(state: BoardState, story: Story): BoardState {
  const current = state.stories[story.id];
  if (current && isNewer(current, story)) return state;

  const merged = { ...story, subtasks: story.subtasks ?? current?.subtasks };
  const column = columnOf(state.layout, story.id);
  if (column === story.columnId) {
    return { stories: { ...state.stories, [story.id]: merged }, layout: state.layout };
  }

  const layout = without(state.layout, story.id);
  layout[story.columnId] = [...(layout[story.columnId] ?? []), story.id];
  return { stories: { ...state.stories, [story.id]: merged }, layout };
}

function isNewer(current: Story, other: Story) {
  if (typeof current.version === "number" && typeof other.version === "number") return current.version > other.version;
  return Date.parse(current.updatedAt) > Date.parse(other.updatedAt);
}

export function setProgress(state: BoardState, storyId: string, progress: SubtaskProgress): BoardState {
  const story = state.stories[storyId];
  if (!story) return state;
  return { ...state, stories: { ...state.stories, [storyId]: { ...story, subtasks: progress } } };
}

/** The comment of an event as the comments list shows it; `mine` is whether the person viewing wrote it. */
export function commentOf(event: CommentChanged, viewerId: string | null): Comment | null {
  return event.comment ? { ...event.comment, mine: viewerId !== null && event.comment.authorId === viewerId } : null;
}

/** Whether a comment event belongs to a comments list: a story's own (no subtask) or one subtask's. */
export function commentInScope(event: CommentChanged, scope: string): boolean {
  const [kind, key] = scope.split("/");
  const upper = (key ?? "").toUpperCase();
  return kind === "subtasks"
    ? event.subtaskKey?.toUpperCase() === upper
    : event.subtaskKey === null && event.storyKey.toUpperCase() === upper;
}
