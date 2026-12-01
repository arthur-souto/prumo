import { act, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { RealtimeProvider } from "@/lib/realtime/RealtimeProvider";
import { stubChannel } from "@/test/realtime";
import { renderWithProviders } from "@/test/render";
import { ConnectionStatus, SHOW_AFTER_MS, connectionState } from "./ConnectionStatus";

function mount(locale: "en" | "pt" = "en") {
  return renderWithProviders(
    <RealtimeProvider workspaceId="w1">
      <ConnectionStatus />
    </RealtimeProvider>,
    { locale },
  );
}

/** Lets time pass in small steps, so the channel's promises settle in between, as they would in a browser. */
async function elapse(ms: number) {
  for (let left = ms; left > 0; left -= 100) {
    await act(() => vi.advanceTimersByTimeAsync(Math.min(100, left)));
  }
}

const indicator = () => document.querySelector("[data-state]");
const announced = () => screen.getByRole("status").textContent;

async function connected(channel: ReturnType<typeof stubChannel>) {
  await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());
  act(() => channel.push("presence.snapshot", { members: [] }));
  await vi.waitFor(() => expect(indicator()?.getAttribute("data-state")).toBe("connected"));
}

describe("connectionState", () => {
  it("reads open as connected, trying as reconnecting and given up (or none) as offline", () => {
    expect(connectionState("open")).toBe("connected");
    expect(connectionState("connecting")).toBe("reconnecting");
    expect(connectionState("reconnecting")).toBe("reconnecting");
    expect(connectionState("closed")).toBe("offline");
    expect(connectionState("idle")).toBe("offline");
  });
});

describe("ConnectionStatus", () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.spyOn(Math, "random").mockReturnValue(0);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it("shows nothing while the first connection settles, then a live dot that is not announced", async () => {
    const channel = stubChannel();
    mount();
    expect(indicator()).toBeNull();

    await connected(channel);

    expect(screen.getByText("Live")).toBeInTheDocument();
    expect(announced()).toBe("");
  });

  it("ignores a short drop, and shows and announces a longer one and the way back", async () => {
    const channel = stubChannel();
    mount();
    await connected(channel);

    // the stream ends and the next attempt succeeds within the backoff: nothing changes on screen
    act(() => channel.down());
    channel.up();
    await vi.waitFor(() => expect(channel.fetch.mock.calls.length).toBe(2));
    act(() => channel.push("presence.snapshot", { members: [] }));
    await elapse(SHOW_AFTER_MS + 100);
    expect(indicator()?.getAttribute("data-state")).toBe("connected");
    expect(announced()).toBe("");

    act(() => channel.down());
    await elapse(SHOW_AFTER_MS + 100);
    expect(indicator()?.getAttribute("data-state")).toBe("reconnecting");
    expect(screen.getByText("Reconnecting…")).toBeVisible();
    expect(announced()).toBe("Connection lost. Reconnecting…");

    channel.up();
    await elapse(30_000);
    act(() => channel.push("presence.snapshot", { members: [] }));
    await vi.waitFor(() => expect(indicator()?.getAttribute("data-state")).toBe("connected"));
    expect(announced()).toBe("Back online. The board is live again.");
  });

  it("says offline when the server refuses the channel for good, in Portuguese too", async () => {
    stubChannel({ status: 403 });
    mount("pt");

    await elapse(SHOW_AFTER_MS + 100);

    expect(indicator()?.getAttribute("data-state")).toBe("offline");
    expect(screen.getByText("Offline")).toBeInTheDocument();
  });
});
