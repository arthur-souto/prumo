import { describe, expect, it } from "vitest";
import { safeRedirectPath, withNext } from "./next-path";

describe("safeRedirectPath", () => {
  it("keeps a path on this site", () => {
    expect(safeRedirectPath("/convites/abc")).toBe("/convites/abc");
    expect(safeRedirectPath("/workspaces/1/board?story=PRU-1")).toBe("/workspaces/1/board?story=PRU-1");
  });

  it.each([null, undefined, "", "https://evil.example", "//evil.example", "/\\evil.example", "/ok\nSet-Cookie:x", "convites/abc"])(
    "refuses %j",
    (value) => {
      expect(safeRedirectPath(value)).toBe("/");
    },
  );
});

describe("withNext", () => {
  it("adds the path to come back to, and nothing for the home page", () => {
    expect(withNext("/login", "/convites/a b")).toBe("/login?next=%2Fconvites%2Fa%20b");
    expect(withNext("/register", "/")).toBe("/register");
  });
});
