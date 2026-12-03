import { act, renderHook } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { useStoredValue } from "./use-stored-value";

describe("useStoredValue", () => {
  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it("reads the stored value and shares a new one with every reader", () => {
    localStorage.setItem("k", "1");
    const first = renderHook(() => useStoredValue("k"));
    const second = renderHook(() => useStoredValue("k"));

    expect(first.result.current[0]).toBe("1");

    act(() => first.result.current[1]("0"));

    expect(second.result.current[0]).toBe("0");
    expect(localStorage.getItem("k")).toBe("0");
  });

  it("keeps the value for the visit when the storage refuses it", () => {
    vi.spyOn(Storage.prototype, "setItem").mockImplementation(() => {
      throw new Error("full");
    });
    const { result } = renderHook(() => useStoredValue("refused"));

    act(() => result.current[1]("1"));

    expect(result.current[0]).toBe("1");
  });
});
