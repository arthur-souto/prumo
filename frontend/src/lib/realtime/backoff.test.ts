import { describe, expect, it } from "vitest";
import { BASE_DELAY_MS, MAX_DELAY_MS, backoffDelay } from "./backoff";

describe("backoffDelay", () => {
  it("doubles with each attempt, between half and the full value", () => {
    expect(backoffDelay(0, () => 0)).toBe(BASE_DELAY_MS / 2);
    expect(backoffDelay(0, () => 1)).toBe(BASE_DELAY_MS);
    expect(backoffDelay(3, () => 1)).toBe(BASE_DELAY_MS * 8);
    expect(backoffDelay(3, () => 0)).toBe(BASE_DELAY_MS * 4);
  });

  it("never waits longer than the cap", () => {
    expect(backoffDelay(50, () => 1)).toBe(MAX_DELAY_MS);
    expect(backoffDelay(50, () => 0)).toBe(MAX_DELAY_MS / 2);
  });
});
