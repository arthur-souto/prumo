import { describe, expect, it } from "vitest";
import { lineDiff } from "./text-diff";

describe("lineDiff", () => {
  it("marks the lines only one text has and keeps the common ones in order", () => {
    expect(lineDiff("a\nb\nc", "a\nx\nc")).toEqual([
      { kind: "same", text: "a" },
      { kind: "removed", text: "b" },
      { kind: "added", text: "x" },
      { kind: "same", text: "c" },
    ]);
  });

  it("handles an empty side", () => {
    expect(lineDiff("", "a")).toEqual([{ kind: "added", text: "a" }]);
    expect(lineDiff("a", "")).toEqual([{ kind: "removed", text: "a" }]);
    expect(lineDiff("", "")).toEqual([]);
  });

  it("still answers for very long texts, without matching lines", () => {
    const long = Array.from({ length: 500 }, (_, index) => `l${index}`).join("\n");

    expect(lineDiff(long, long).every((line) => line.kind !== "same")).toBe(true);
  });
});
