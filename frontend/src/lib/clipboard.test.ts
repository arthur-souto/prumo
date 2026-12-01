import { afterEach, describe, expect, it, vi } from "vitest";
import { copyText } from "./clipboard";

function stubClipboard(clipboard: Partial<Clipboard> | undefined) {
  Object.defineProperty(navigator, "clipboard", { configurable: true, value: clipboard });
}

afterEach(() => {
  vi.unstubAllGlobals();
  stubClipboard(undefined);
  Reflect.deleteProperty(document, "execCommand");
});

describe("copyText", () => {
  it("starts the write during the click with a ClipboardItem that waits for the text", async () => {
    const written: Record<string, Promise<Blob>>[] = [];
    vi.stubGlobal("ClipboardItem", class { constructor(public items: Record<string, Promise<Blob>>) { written.push(items); } });
    const write = vi.fn().mockResolvedValue(undefined);
    stubClipboard({ write, writeText: vi.fn() });

    let resolve!: (text: string) => void;
    const copied = copyText(new Promise<string>((done) => (resolve = done)));
    expect(write).toHaveBeenCalledTimes(1);

    resolve("# PRU-1");
    expect(await copied).toBe(true);
    expect(await (await written[0]["text/plain"]).text()).toBe("# PRU-1");
  });

  it("falls back to writeText when the browser has no ClipboardItem or refuses it", async () => {
    vi.stubGlobal("ClipboardItem", class {});
    const writeText = vi.fn().mockResolvedValue(undefined);
    stubClipboard({ write: vi.fn().mockRejectedValue(new Error("denied")), writeText });

    expect(await copyText(Promise.resolve("text"))).toBe(true);
    expect(writeText).toHaveBeenCalledWith("text");
  });

  it("uses the copy command where there is no clipboard API, as on plain http from a network address", async () => {
    let data = "";
    const execCommand = vi.fn(() => {
      const event = new Event("copy", { cancelable: true }) as ClipboardEvent;
      Object.defineProperty(event, "clipboardData", { value: { setData: (_type: string, value: string) => (data = value) } });
      document.dispatchEvent(event);
      return true;
    });
    Object.defineProperty(document, "execCommand", { configurable: true, value: execCommand });

    expect(await copyText(Promise.resolve("text"))).toBe(true);
    expect(execCommand).toHaveBeenCalledWith("copy");
    expect(data).toBe("text");
    expect(document.querySelector("textarea")).toBeNull();
  });

  it("does not claim a copy when the copy command says yes but no copy happened", async () => {
    Object.defineProperty(document, "execCommand", { configurable: true, value: vi.fn(() => true) });

    expect(await copyText(Promise.resolve("text"))).toBe(false);
  });

  it("says it did not copy when nothing works", async () => {
    stubClipboard({ writeText: vi.fn().mockRejectedValue(new Error("denied")) });

    expect(await copyText(Promise.resolve("text"))).toBe(false);
  });
});
