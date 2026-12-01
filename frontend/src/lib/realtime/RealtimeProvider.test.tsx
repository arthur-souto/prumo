import { act, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { originSession } from "./origin";
import { RealtimeProvider, useRealtime, useRealtimeSession, useRealtimeStatus, useResumeFrom, type ResumePosition } from "./RealtimeProvider";

type Answer = number | string[] | "hang" | "fail";

/** A fetch that answers each call in turn: a status, a stream of SSE chunks that then ends, a stream left open, or a network error. */
function stubFetch(...answers: Answer[]) {
  let call = 0;
  const spy = vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
    const answer = answers[Math.min(call++, answers.length - 1)];
    if (answer === "fail") throw new TypeError("network");
    if (typeof answer === "number") return new Response(null, { status: answer });

    const encoder = new TextEncoder();
    const body = new ReadableStream<Uint8Array>({
      start(controller) {
        if (answer === "hang") {
          controller.enqueue(encoder.encode('data:{"type":"presence.snapshot","payload":{"members":[]}}\n\n'));
          init?.signal?.addEventListener("abort", () => controller.error(new DOMException("aborted", "AbortError")));
          return;
        }
        for (const chunk of answer) controller.enqueue(encoder.encode(chunk));
        controller.close();
      },
    });
    return new Response(body, { status: 200, headers: { "Content-Type": "text/event-stream" } });
  });
  vi.stubGlobal("fetch", spy);
  return spy;
}

function Probe({ onLeft }: { onLeft?: (payload: unknown) => void }) {
  const status = useRealtimeStatus();
  const session = useRealtimeSession();
  useRealtime("presence.left", (payload) => onLeft?.(payload));
  return (
    <p>
      <span data-testid="status">{status}</span>
      <span data-testid="session">{session}</span>
    </p>
  );
}

function mount(onLeft?: (payload: unknown) => void) {
  return render(
    <RealtimeProvider workspaceId="w1">
      <Probe onLeft={onLeft} />
    </RealtimeProvider>,
  );
}

const status = () => screen.getByTestId("status").textContent;

describe("RealtimeProvider", () => {
  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("connects through the route handler with this tab's session and is open once the snapshot arrives", async () => {
    const fetch = stubFetch("hang");
    mount();

    await vi.waitFor(() => expect(status()).toBe("open"));
    const url = String(fetch.mock.calls[0][0]);
    expect(url).toMatch(/^\/api\/workspaces\/w1\/realtime\?sessionId=[0-9a-f-]{36}$/);
    expect(url).toContain(screen.getByTestId("session").textContent);
  });

  it("hands each message to the handlers of its type", async () => {
    stubFetch(['data:{"type":"presence.snapshot","payload":{}}\n\n', 'data:{"type":"presence.left","payload":{"userId":"u1"}}\n\n'], "hang");
    const onLeft = vi.fn();
    mount(onLeft);

    await vi.waitFor(() => expect(onLeft).toHaveBeenCalledWith({ userId: "u1" }));
  });

  it("stops for good on 403 and on 404", async () => {
    for (const code of [403, 404]) {
      const fetch = stubFetch(code);
      const view = mount();

      await vi.waitFor(() => expect(status()).toBe("closed"));
      await act(() => vi.advanceTimersByTimeAsync(60_000));
      expect(fetch).toHaveBeenCalledTimes(1);
      view.unmount();
    }
  });

  it("retries a 401 once right away, since the proxy renews the session", async () => {
    const fetch = stubFetch(401, "hang");
    mount();

    await vi.waitFor(() => expect(status()).toBe("open"));
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("gives up after a second 401", async () => {
    const fetch = stubFetch(401, 401);
    mount();

    await vi.waitFor(() => expect(status()).toBe("closed"));
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it("reconnects with a growing wait when the server is unreachable, and the page keeps working", async () => {
    vi.spyOn(Math, "random").mockReturnValue(1);
    const fetch = stubFetch("fail", "fail", "fail", "hang");
    mount();

    await vi.waitFor(() => expect(status()).toBe("reconnecting"));
    expect(fetch).toHaveBeenCalledTimes(1);
    await act(() => vi.advanceTimersByTimeAsync(1_000));
    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    // the second wait is twice the first
    await act(() => vi.advanceTimersByTimeAsync(1_500));
    expect(fetch).toHaveBeenCalledTimes(2);
    await act(() => vi.advanceTimersByTimeAsync(600));
    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(3));
    await act(() => vi.advanceTimersByTimeAsync(4_000));
    await vi.waitFor(() => expect(status()).toBe("open"));
  });

  it("reconnects when the server ends the stream (the token expired)", async () => {
    const fetch = stubFetch(['data:{"type":"presence.snapshot","payload":{}}\n\n'], "hang");
    mount();

    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(1));
    await act(() => vi.advanceTimersByTimeAsync(1_000));
    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    await vi.waitFor(() => expect(status()).toBe("open"));
  });

  it("asks each new connection to resume from where the page's data stands at that moment", async () => {
    const fetch = stubFetch(['data:{"type":"presence.snapshot","payload":{}}\n\n'], "hang");
    let at: ResumePosition | null = { epoch: "e 1", version: 4 };
    function Board() {
      useResumeFrom(() => at);
      return null;
    }
    render(
      <RealtimeProvider workspaceId="w1">
        <Board />
      </RealtimeProvider>,
    );

    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(1));
    expect(String(fetch.mock.calls[0][0])).toMatch(/&epoch=e%201&since=4$/);
    at = { epoch: "e1", version: 9 };
    await act(() => vi.advanceTimersByTimeAsync(1_000));
    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(2));
    expect(String(fetch.mock.calls[1][0])).toMatch(/&epoch=e1&since=9$/);
  });

  it("connects without a position when no page gave one", async () => {
    const fetch = stubFetch("hang");
    mount();

    await vi.waitFor(() => expect(fetch).toHaveBeenCalledTimes(1));
    expect(String(fetch.mock.calls[0][0])).not.toContain("since=");
  });

  it("lends this tab's id to the changes it sends while mounted", async () => {
    stubFetch("hang");
    const view = mount();
    await vi.waitFor(() => expect(status()).toBe("open"));

    expect(originSession()).toBe(screen.getByTestId("session").textContent);
    view.unmount();
    expect(originSession()).toBeNull();
  });

  it("aborts the stream when it unmounts", async () => {
    const fetch = stubFetch("hang");
    const view = mount();
    await vi.waitFor(() => expect(status()).toBe("open"));

    view.unmount();

    const signal = (fetch.mock.calls[0][1] as RequestInit).signal as AbortSignal;
    expect(signal.aborted).toBe(true);
  });

  it("outside a workspace the hooks do nothing", () => {
    render(<Probe />);

    expect(status()).toBe("idle");
    expect(screen.getByTestId("session").textContent).toBe("");
  });
});
