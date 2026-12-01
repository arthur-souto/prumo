import { act, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { renderWithProviders } from "@/test/render";
import { router } from "@/test/navigation";
import { ana, bruno, stubChannel } from "@/test/realtime";
import { RealtimeProvider } from "./RealtimeProvider";
import { EDITING_IDLE_MS, HEARTBEAT_INTERVAL_MS, HIDDEN_AWAY_AFTER_MS, PresenceProvider, STALE_AFTER_MS, usePresence } from "./presence";

function Probe() {
  const { others, viewersOf, editorsOf, setEditing } = usePresence();
  return (
    <>
      <p data-testid="editors">{editorsOf("pru-1", "description").map((editor) => editor.name).join(",")}</p>
      <button onClick={() => setEditing("description")}>type description</button>
      <button onClick={() => setEditing("title")}>type title</button>
      <button onClick={() => setEditing(null)}>stop typing</button>
      <p data-testid="others">{others.map((other) => `${other.name}:${other.viewing.join("+")}`).join(",")}</p>
      <p data-testid="viewers">{viewersOf("pru-1").map((viewer) => viewer.name).join(",")}</p>
    </>
  );
}

function mount() {
  return renderWithProviders(
    <RealtimeProvider workspaceId="w1">
      <PresenceProvider workspaceId="w1">
        <Probe />
      </PresenceProvider>
    </RealtimeProvider>,
  );
}

const others = () => screen.getByTestId("others").textContent;

describe("PresenceProvider", () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    router.reset();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("starts from the snapshot and follows joined, viewing and left, sorted by name", async () => {
    const channel = stubChannel();
    mount();
    await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());

    act(() => channel.push("presence.snapshot", { members: [bruno, { bogus: true }] }));
    await vi.waitFor(() => expect(others()).toBe("Bruno:"));

    act(() => channel.push("presence.joined", { ...ana, viewing: ["PRU-1"] }));
    await vi.waitFor(() => expect(others()).toBe("Ana:PRU-1,Bruno:"));
    expect(screen.getByTestId("viewers").textContent).toBe("Ana");

    act(() => channel.push("presence.viewing", { userId: bruno.userId, viewing: ["PRU-1", "PRU-2"] }));
    await vi.waitFor(() => expect(screen.getByTestId("viewers").textContent).toBe("Ana,Bruno"));

    act(() => channel.push("presence.left", { userId: ana.userId }));
    await vi.waitFor(() => expect(others()).toBe("Bruno:PRU-1+PRU-2"));

    act(() => channel.push("presence.snapshot", { members: [] }));
    await vi.waitFor(() => expect(others()).toBe(""));
  });

  it("a person joining twice (another tab) is listed once", async () => {
    const channel = stubChannel();
    mount();
    await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());

    act(() => {
      channel.push("presence.joined", ana);
      channel.push("presence.joined", { ...ana, viewing: ["PRU-3"] });
    });

    await vi.waitFor(() => expect(others()).toBe("Ana:PRU-3"));
  });

  it("sends a heartbeat at once, then every 10 seconds, with this tab's session and no story", async () => {
    const channel = stubChannel();
    mount();

    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));
    const sessionId = channel.heartbeats[0].sessionId;
    expect(sessionId).toMatch(/^[0-9a-f-]{36}$/);
    expect(channel.heartbeats[0].storyKey).toBeNull();
    const before = channel.heartbeats.length;

    await act(() => vi.advanceTimersByTimeAsync(HEARTBEAT_INTERVAL_MS));
    expect(channel.heartbeats.length).toBe(before + 1);
    expect(channel.heartbeats.every((heartbeat) => heartbeat.sessionId === sessionId)).toBe(true);
  });

  it("sends a heartbeat at once when a story opens or closes, uppercased, and ignores an odd story parameter", async () => {
    const channel = stubChannel();
    mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));

    act(() => router.at("/workspaces/w1/board?story=pru-7"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.storyKey).toBe("PRU-7"));

    act(() => router.at("/workspaces/w1/board?story=../../x"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.storyKey).toBeNull());
  });

  it("sends a heartbeat when the channel opens and when the tab becomes visible again", async () => {
    const channel = stubChannel();
    mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));
    const beforeOpen = channel.heartbeats.length;

    act(() => channel.push("presence.snapshot", { members: [] }));
    await vi.waitFor(() => expect(channel.heartbeats.length).toBe(beforeOpen + 1));

    vi.spyOn(document, "visibilityState", "get").mockReturnValue("visible");
    act(() => {
      document.dispatchEvent(new Event("visibilitychange"));
    });
    expect(channel.heartbeats.length).toBe(beforeOpen + 2);
  });

  it("a tab hidden for two minutes stops its heartbeat, and is back at once when visible", async () => {
    const channel = stubChannel();
    const visibility = vi.spyOn(document, "visibilityState", "get").mockReturnValue("visible");
    mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));

    visibility.mockReturnValue("hidden");
    act(() => {
      document.dispatchEvent(new Event("visibilitychange"));
    });
    // still present while hidden for less than the grace
    let sent = channel.heartbeats.length;
    await act(() => vi.advanceTimersByTimeAsync(HIDDEN_AWAY_AFTER_MS - HEARTBEAT_INTERVAL_MS / 2));
    expect(channel.heartbeats.length).toBeGreaterThan(sent);

    await act(() => vi.advanceTimersByTimeAsync(HEARTBEAT_INTERVAL_MS));
    sent = channel.heartbeats.length;
    await act(() => vi.advanceTimersByTimeAsync(HEARTBEAT_INTERVAL_MS * 6));
    expect(channel.heartbeats.length).toBe(sent);

    visibility.mockReturnValue("visible");
    act(() => {
      document.dispatchEvent(new Event("visibilitychange"));
    });
    expect(channel.heartbeats.length).toBeGreaterThan(sent);
    sent = channel.heartbeats.length;
    await act(() => vi.advanceTimersByTimeAsync(HEARTBEAT_INTERVAL_MS));
    expect(channel.heartbeats.length).toBeGreaterThan(sent);
  });

  it("a tab that is visible again before the grace never stops", async () => {
    const channel = stubChannel();
    const visibility = vi.spyOn(document, "visibilityState", "get").mockReturnValue("hidden");
    mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));

    await act(() => vi.advanceTimersByTimeAsync(HIDDEN_AWAY_AFTER_MS / 2));
    visibility.mockReturnValue("visible");
    act(() => {
      document.dispatchEvent(new Event("visibilitychange"));
    });
    await act(() => vi.advanceTimersByTimeAsync(HIDDEN_AWAY_AFTER_MS));
    const sent = channel.heartbeats.length;
    await act(() => vi.advanceTimersByTimeAsync(HEARTBEAT_INTERVAL_MS));

    expect(channel.heartbeats.length).toBe(sent + 1);
  });

  it("when the channel is refused for good, shows nobody and stops the heartbeat", async () => {
    const channel = stubChannel({ status: 404 });
    mount();
    await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());
    await act(() => vi.advanceTimersByTimeAsync(100));
    const sent = channel.heartbeats.length;

    await act(() => vi.advanceTimersByTimeAsync(HEARTBEAT_INTERVAL_MS * 3));

    expect(channel.heartbeats.length).toBe(sent);
    expect(others()).toBe("");
  });

  it("keeps who was online through a short drop, and forgets them when the channel stays down too long", async () => {
    const channel = stubChannel();
    mount();
    await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());
    act(() => channel.push("presence.snapshot", { members: [ana] }));
    await vi.waitFor(() => expect(others()).toBe("Ana:"));

    act(() => channel.down());
    // let the provider notice the drop (and start counting) before time moves on
    await act(() => vi.advanceTimersByTimeAsync(10));
    await act(() => vi.advanceTimersByTimeAsync(STALE_AFTER_MS - 2_000));
    expect(others()).toBe("Ana:");

    await act(() => vi.advanceTimersByTimeAsync(4_000));
    await vi.waitFor(() => expect(others()).toBe(""));
  });

  it("outside a workspace nobody is online", () => {
    renderWithProviders(<Probe />);

    expect(others()).toBe("");
  });
});

describe("typing in a field", () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    router.reset();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("follows presence.editing for each person", async () => {
    const channel = stubChannel();
    mount();
    await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());
    act(() => channel.push("presence.snapshot", { members: [ana, bruno] }));
    await vi.waitFor(() => expect(others()).toBe("Ana:,Bruno:"));

    act(() => channel.push("presence.editing", { userId: ana.userId, editing: [{ storyKey: "PRU-1", field: "description" }, { storyKey: "PRU-1", field: "labels" }, { bogus: 1 }] }));
    await vi.waitFor(() => expect(screen.getByTestId("editors").textContent).toBe("Ana"));

    act(() => channel.push("presence.editing", { userId: ana.userId, editing: [] }));
    await vi.waitFor(() => expect(screen.getByTestId("editors").textContent).toBe(""));
  });

  it("sends the field with the heartbeat while a story is open, once when it changes, and stops when it ends", async () => {
    const channel = stubChannel();
    const { user } = mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));
    act(() => router.at("/workspaces/w1/board?story=pru-1"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.storyKey).toBe("PRU-1"));

    await user.click(screen.getByText("type description"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.editing).toBe("description"));
    const sent = channel.heartbeats.length;
    await user.click(screen.getByText("type description"));
    expect(channel.heartbeats.length).toBe(sent);

    await user.click(screen.getByText("type title"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.editing).toBe("title"));

    await user.click(screen.getByText("stop typing"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.editing).toBeNull());
  });

  it("stops claiming the field after a minute without typing, but not while the person keeps typing", async () => {
    const channel = stubChannel();
    const { user } = mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));
    act(() => router.at("/workspaces/w1/board?story=pru-1"));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.storyKey).toBe("PRU-1"));

    await user.click(screen.getByText("type description"));
    await act(() => vi.advanceTimersByTimeAsync(EDITING_IDLE_MS - 1_000));
    await user.click(screen.getByText("type description"));
    await act(() => vi.advanceTimersByTimeAsync(EDITING_IDLE_MS - 1_000));
    expect(channel.heartbeats.at(-1)?.editing).toBe("description");

    await act(() => vi.advanceTimersByTimeAsync(2_000));
    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.editing).toBeNull());
  });

  it("never sends a field without an open story", async () => {
    const channel = stubChannel();
    const { user } = mount();
    await vi.waitFor(() => expect(channel.heartbeats.length).toBeGreaterThanOrEqual(1));

    await user.click(screen.getByText("type description"));

    await vi.waitFor(() => expect(channel.heartbeats.at(-1)?.editing).toBeNull());
  });
});
