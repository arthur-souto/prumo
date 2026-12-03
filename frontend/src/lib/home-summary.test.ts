import { describe, expect, it } from "vitest";
import { percentDone, totalProgress } from "./home-summary";

describe("home summary", () => {
  it("adds up the stories of every workspace", () => {
    expect(totalProgress([{ total: 2, done: 1 }, { total: 3, done: 3 }])).toEqual({ total: 5, done: 4 });
    expect(totalProgress([])).toEqual({ total: 0, done: 0 });
  });

  it("never rounds up to a full bar", () => {
    expect(percentDone({ total: 200, done: 199 })).toBe(99);
    expect(percentDone({ total: 0, done: 0 })).toBe(0);
  });
});
