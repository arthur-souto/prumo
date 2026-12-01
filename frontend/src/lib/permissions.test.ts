import { describe, expect, it } from "vitest";
import { can, PERMISSIONS } from "./permissions";

describe("can", () => {
  it("grants only what the server's list contains", () => {
    expect(can(["VIEW", "COMMENT"], "COMMENT")).toBe(true);
    expect(can(["VIEW", "COMMENT"], "EDIT_STORIES")).toBe(false);
    expect(can(PERMISSIONS, "DELETE_WORKSPACE")).toBe(true);
  });

  it("grants nothing when the list is missing", () => {
    expect(can(undefined, "VIEW")).toBe(false);
    expect(can(null, "VIEW")).toBe(false);
    expect(can([], "VIEW")).toBe(false);
  });
});
