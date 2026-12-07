import { describe, expect, it } from "vitest";
import { story } from "@/test/fixtures";
import {
  asBoardEvent,
  commentInScope,
  commentOf,
  moveStory,
  removeStory,
  sequence,
  setProgress,
  upsertStory,
  type BoardState,
  type CommentChanged,
} from "./board-events";
import type { Story } from "./board-types";

const a = story({ key: "PRU-1", columnId: "todo" });
const b = story({ key: "PRU-2", columnId: "todo" });
const c = story({ key: "PRU-3", columnId: "done" });

function state(...stories: Story[]): BoardState {
  const layout: Record<string, string[]> = { todo: [], doing: [], done: [] };
  for (const item of stories) layout[item.columnId].push(item.id);
  return { stories: Object.fromEntries(stories.map((item) => [item.id, item])), layout };
}

const moved = (storyId: string, columnId: string, afterStoryId: string | null) => ({
  storyId,
  key: "PRU-X",
  fromColumnId: "todo",
  columnId,
  afterStoryId,
  columnSource: "USER" as const,
});

describe("sequence", () => {
  const at = { epoch: "e1", version: 5 };

  it("applies the next version, drops what the board already has, and reloads on a gap", () => {
    expect(sequence(at, { epoch: "e1", version: 6 })).toBe("apply");
    expect(sequence(at, { epoch: "e1", version: 5 })).toBe("drop");
    expect(sequence(at, { epoch: "e1", version: 2 })).toBe("drop");
    expect(sequence(at, { epoch: "e1", version: 8 })).toBe("reload");
  });

  it("reloads when the server restarted (another epoch) or there is no position yet", () => {
    expect(sequence(at, { epoch: "e2", version: 6 })).toBe("reload");
    expect(sequence(at, { epoch: "e2", version: 1 })).toBe("reload");
    expect(sequence(null, { epoch: "e1", version: 6 })).toBe("reload");
  });
});

describe("asBoardEvent", () => {
  it("reads the header and refuses messages without one", () => {
    const event = asBoardEvent({ type: "story.deleted", epoch: "e1", version: 3, at: "x", origin: "tab", actor: { userId: "u1", source: "USER" }, payload: { storyId: "s" } });

    expect(event).toMatchObject({ type: "story.deleted", version: 3, origin: "tab", actor: { userId: "u1", source: "USER" } });
    expect(asBoardEvent({ type: "presence.left", payload: { userId: "u1" } })).toBeNull();
    expect(asBoardEvent({ type: "story.deleted", epoch: "e1", version: 0, payload: {} })).toBeNull();
    expect(asBoardEvent({ type: "story.deleted", epoch: "e1", version: 1.5, payload: {} })).toBeNull();
    expect(asBoardEvent({ type: "story.deleted", epoch: "e1", version: 1, payload: null })).toBeNull();
    expect(asBoardEvent(null)).toBeNull();
  });

  it("treats a missing origin or actor as none and any unknown source as a person", () => {
    expect(asBoardEvent({ type: "x", epoch: "e", version: 1, payload: {}, actor: { userId: 7, source: "ROBOT" } })).toMatchObject({
      origin: null,
      actor: { userId: null, source: "USER" },
    });
  });

  it("keeps GITHUB and AGENT as the source of the actor", () => {
    expect(asBoardEvent({ type: "x", epoch: "e", version: 1, payload: {}, actor: { userId: "u1", source: "AGENT" } })).toMatchObject({
      actor: { userId: "u1", source: "AGENT" },
    });
    expect(asBoardEvent({ type: "x", epoch: "e", version: 1, payload: {}, actor: { userId: null, source: "GITHUB" } })).toMatchObject({
      actor: { userId: null, source: "GITHUB" },
    });
  });
});

describe("moveStory", () => {
  it("puts the card right below the story above it, at the top when there is none", () => {
    const start = state(a, b, c);

    const below = moveStory(start, moved(c.id, "todo", a.id));
    const top = moveStory(start, moved(c.id, "todo", null));

    expect(below.layout.todo).toEqual([a.id, c.id, b.id]);
    expect(below.layout.done).toEqual([]);
    expect(below.stories[c.id].columnId).toBe("todo");
    expect(top.layout.todo).toEqual([c.id, a.id, b.id]);
  });

  it("is idempotent and never duplicates a card", () => {
    const once = moveStory(state(a, b, c), moved(c.id, "todo", a.id));
    const twice = moveStory(once, moved(c.id, "todo", a.id));

    expect(twice.layout).toEqual(once.layout);
    expect(Object.values(twice.layout).flat().filter((id) => id === c.id)).toHaveLength(1);
  });

  it("goes to the end when the story above is not there, and ignores a card the board does not know", () => {
    const start = state(a, b, c);

    expect(moveStory(start, moved(a.id, "done", "unknown")).layout.done).toEqual([c.id, a.id]);
    expect(moveStory(start, moved("unknown", "done", null))).toBe(start);
  });
});

describe("upsertStory", () => {
  it("adds a new card at the end of its column and replaces a known one in place", () => {
    const fresh = story({ key: "PRU-9", columnId: "todo" });
    const renamed = { ...a, title: "Renamed", updatedAt: "2030-01-01T00:00:00Z" };

    const added = upsertStory(state(a, b), fresh);
    const replaced = upsertStory(added, renamed);

    expect(added.layout.todo).toEqual([a.id, b.id, fresh.id]);
    expect(replaced.layout.todo).toEqual([a.id, b.id, fresh.id]);
    expect(replaced.stories[a.id].title).toBe("Renamed");
  });

  it("keeps the board's story when the fetched one is older, and its progress when the fetch has none", () => {
    const newer = { ...a, title: "Newer", updatedAt: "2030-01-02T00:00:00Z", subtasks: { total: 2, done: 1 } };
    const older = { ...a, title: "Older", updatedAt: "2030-01-01T00:00:00Z" };
    const start = state(newer);

    expect(upsertStory(start, older)).toBe(start);
    expect(upsertStory(start, { ...newer, title: "Same time", subtasks: undefined }).stories[a.id]).toMatchObject({
      title: "Same time",
      subtasks: { total: 2, done: 1 },
    });
  });

  it("compares the story's own version when both have one, and updatedAt otherwise", () => {
    const current = { ...a, version: 5, updatedAt: "2030-01-01T00:00:00Z" };
    const start = state(current);

    // a lower version loses even with a later updatedAt (clocks of two instances differ)
    expect(upsertStory(start, { ...current, version: 4, title: "Old", updatedAt: "2031-01-01T00:00:00Z" })).toBe(start);
    expect(upsertStory(start, { ...current, version: 6, title: "New", updatedAt: "2029-01-01T00:00:00Z" }).stories[a.id].title).toBe("New");
    expect(upsertStory(start, { ...current, version: undefined, updatedAt: "2029-01-01T00:00:00Z" })).toBe(start);
  });

  it("moves a card whose column changed to the end of its new column", () => {
    const next = upsertStory(state(a, b, c), { ...a, columnId: "done", updatedAt: "2030-01-01T00:00:00Z" });

    expect(next.layout.todo).toEqual([b.id]);
    expect(next.layout.done).toEqual([c.id, a.id]);
  });
});

describe("removeStory and setProgress", () => {
  it("removes a card once, and sets a card's subtask progress", () => {
    const removed = removeStory(state(a, b), a.id);

    expect(removed.layout.todo).toEqual([b.id]);
    expect(removed.stories[a.id]).toBeUndefined();
    expect(removeStory(removed, a.id)).toBe(removed);
    expect(setProgress(state(a), a.id, { total: 3, done: 2 }).stories[a.id].subtasks).toEqual({ total: 3, done: 2 });
    expect(setProgress(removed, a.id, { total: 1, done: 1 })).toBe(removed);
  });
});

describe("comments", () => {
  const change = (subtaskKey: string | null): CommentChanged => ({
    commentId: "c1",
    storyKey: "PRU-1",
    subtaskKey,
    comment: { id: "c1", authorId: "u1", authorName: "Ana", authorAvatarUrl: null, subtaskKey, body: "Hi", createdAt: "x", editedAt: null },
  });

  it("belong to the story's own list or to one subtask's", () => {
    expect(commentInScope(change(null), "stories/pru-1")).toBe(true);
    expect(commentInScope(change("PRU-2"), "stories/PRU-1")).toBe(false);
    expect(commentInScope(change("PRU-2"), "subtasks/PRU-2")).toBe(true);
    expect(commentInScope(change(null), "subtasks/PRU-2")).toBe(false);
  });

  it("are mine only when the viewer wrote them", () => {
    expect(commentOf(change(null), "u1")?.mine).toBe(true);
    expect(commentOf(change(null), "u2")?.mine).toBe(false);
    expect(commentOf(change(null), null)?.mine).toBe(false);
    expect(commentOf({ ...change(null), comment: null }, "u1")).toBeNull();
  });
});
