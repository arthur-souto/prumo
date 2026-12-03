import { describe, expect, it } from "vitest";
import type { Board, Column } from "./board-types";
import { percentDone, storyProgress, totalProgress } from "./home-summary";

const column = (id: string, kind: Column["kind"], position: number): Column => ({ id, name: id, kind, position });
const board = (columns: Column[], columnIds: string[]) => ({ columns, stories: columnIds.map((columnId) => ({ columnId })) }) as unknown as Board;

describe("home summary", () => {
  it("counts the done column even when another column comes after it", () => {
    const columns = [column("todo", "TODO", 0), column("done", "DONE", 1), column("archive", "CUSTOM", 2)];

    expect(storyProgress(board(columns, ["todo", "done", "done", "archive"]))).toEqual({ total: 4, done: 2 });
  });

  it("falls back to the last column when there is no done column", () => {
    const columns = [column("shipped", "CUSTOM", 1), column("todo", "TODO", 0)];

    expect(storyProgress(board(columns, ["todo", "shipped"]))).toEqual({ total: 2, done: 1 });
  });

  it("reports no totals when any board is unavailable", () => {
    expect(totalProgress([{ total: 2, done: 1 }, null])).toBeNull();
    expect(totalProgress([{ total: 2, done: 1 }, { total: 3, done: 3 }])).toEqual({ total: 5, done: 4 });
  });

  it("never rounds up to a full bar", () => {
    expect(percentDone({ total: 200, done: 199 })).toBe(99);
    expect(percentDone({ total: 0, done: 0 })).toBe(0);
  });
});
