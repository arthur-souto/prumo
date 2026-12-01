import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { board, member, story } from "@/test/fixtures";
import { requests } from "@/test/fetch";
import { stubChannel } from "@/test/realtime";
import { renderWithProviders } from "@/test/render";
import { RealtimeProvider } from "@/lib/realtime/RealtimeProvider";
import type { Board, Story } from "@/lib/board-types";
import { BoardView } from "./BoardView";
import { HIDDEN_RELOAD_AFTER_MS, STALE_BOARD_AFTER_MS } from "./useLiveBoard";

const BASE = "/api/workspaces/w1";
const login = story({ key: "PRU-1", title: "Login page", columnId: "todo" });
const reset = story({ key: "PRU-2", title: "Reset password", columnId: "todo" });
const deploy = story({ key: "PRU-3", title: "Deploy", columnId: "done" });
const ana = member({ id: "u-ana", name: "Ana" });
const initial: Board = board({ stories: [login, reset, deploy], sync: { epoch: "e1", version: 10 } });

type Routes = NonNullable<Parameters<typeof stubChannel>[0]>["routes"];

async function live({ routes = [] as Routes, start = initial } = {}) {
  const channel = stubChannel({ routes });
  const view = renderWithProviders(
    <RealtimeProvider workspaceId="w1" userId="u-me">
      <BoardView
        workspaceId="w1"
        canManageBoard
        initialBoard={start}
        initialRepositories={[]}
        members={[ana]}
        sprints={[]}
        hasGithubToken={false}
      />
    </RealtimeProvider>,
  );
  await waitFor(() => expect(requests(channel.fetch, "GET").some((call) => call.url.pathname.endsWith("/realtime"))).toBe(true));
  const session = new URL(String(channel.fetch.mock.calls.find(([url]) => String(url).includes("/realtime"))?.[0]), "http://localhost")
    .searchParams.get("sessionId");
  channel.push("presence.snapshot", { members: [] });
  return { channel, session, ...view };
}

const column = (name: string) => screen.getByRole("region", { name, hidden: true });
const titles = (name: string) =>
  within(column(name))
    .queryAllByRole("button")
    .filter((element) => element.tagName === "LI")
    .map((card) => within(card).getAllByRole("button")[0].textContent);

const moved = (target: Story, columnId: string, afterStoryId: string | null) => ({
  storyId: target.id,
  key: target.key,
  fromColumnId: target.columnId,
  columnId,
  afterStoryId,
  columnSource: "USER",
});

/** Lets time pass in small steps, so the channel's promises settle in between. */
async function elapse(ms: number) {
  for (let left = ms; left > 0; left -= 100) {
    await act(() => vi.advanceTimersByTimeAsync(Math.min(100, left)));
  }
}

describe("BoardView, live", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("moves a card a colleague moved, right below the story above it, without asking the server", async () => {
    const { channel } = await live();

    act(() => channel.event("story.moved", moved(deploy, "todo", login.id), { version: 11 }));

    await waitFor(() => expect(titles("To Do")).toEqual(["Login page", "Deploy", "Reset password"]));
    expect(titles("Done")).toEqual([]);
    expect(requests(channel.fetch).filter((call) => !call.url.pathname.endsWith("/realtime"))).toEqual([]);
  });

  it("fetches a story a colleague created or edited once, and shows it", async () => {
    const created = story({ key: "PRU-9", title: "Brand new", columnId: "done" });
    const renamed = { ...reset, title: "Reset it", updatedAt: "2030-01-01T00:00:00Z" };
    const { channel } = await live({
      routes: [
        { method: "GET", path: `${BASE}/stories/PRU-9`, body: created },
        { method: "GET", path: `${BASE}/stories/PRU-2`, body: renamed },
      ],
    });

    act(() => channel.event("story.created", { storyId: created.id, key: "PRU-9", changed: [] }, { version: 11 }));
    act(() => channel.event("story.updated", { storyId: reset.id, key: "PRU-2", changed: ["title"] }, { version: 12 }));

    await waitFor(() => expect(titles("Done")).toEqual(["Deploy", "Brand new"]));
    await waitFor(() => expect(titles("To Do")).toEqual(["Login page", "Reset it"]));
    expect(requests(channel.fetch, "GET", `${BASE}/stories/PRU-9`)).toHaveLength(1);
  });

  it("ignores a duplicate or old event and reloads the board on a gap or after a restart", async () => {
    const after: Board = board({ stories: [login, deploy], sync: { epoch: "e2", version: 3 } });
    const { channel } = await live({
      routes: [
        { method: "GET", path: `${BASE}/board`, body: after },
        { method: "GET", path: `${BASE}/repositories`, body: [] },
      ],
    });

    act(() => channel.event("story.deleted", { storyId: reset.id, key: "PRU-2" }, { version: 10 }));
    act(() => channel.event("story.deleted", { storyId: reset.id, key: "PRU-2" }, { version: 9 }));
    await waitFor(() => expect(titles("To Do")).toEqual(["Login page", "Reset password"]));
    expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(0);

    act(() => channel.event("story.deleted", { storyId: login.id, key: "PRU-1" }, { version: 13 }));
    await waitFor(() => expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(1));
    await waitFor(() => expect(titles("To Do")).toEqual(["Login page"]));

    // the reload brought epoch e2 at version 3: its next version applies, another epoch reloads again
    act(() => channel.event("story.moved", moved(deploy, "todo", null), { version: 4, epoch: "e2" }));
    await waitFor(() => expect(titles("To Do")).toEqual(["Deploy", "Login page"]));
    act(() => channel.event("story.moved", moved(login, "done", null), { version: 5, epoch: "e3" }));
    await waitFor(() => expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(2));
  });

  it("skips its own changes but applies those of the person's other tabs", async () => {
    const { channel, session } = await live();

    act(() => channel.event("story.deleted", { storyId: reset.id, key: "PRU-2" }, { version: 11, origin: session }));
    act(() => channel.event("story.moved", moved(login, "doing", null), { version: 12, origin: "another-tab", userId: "u-me" }));

    await waitFor(() => expect(titles("In Progress")).toEqual(["Login page"]));
    expect(titles("To Do")).toEqual(["Reset password"]);
  });

  it("updates a card's subtask progress and reloads on a board-wide change", async () => {
    const { channel } = await live({
      routes: [
        { method: "GET", path: `${BASE}/board`, body: { ...initial, columns: initial.columns.slice(0, 2), sync: { epoch: "e1", version: 12 } } },
        { method: "GET", path: `${BASE}/repositories`, body: [] },
      ],
    });

    act(() =>
      channel.event("subtask.updated", { subtaskId: "t1", key: "PRU-7", storyId: login.id, storyKey: "PRU-1", changed: ["status"], progress: { total: 4, done: 3 } }, { version: 11 }),
    );
    await waitFor(() => expect(within(column("To Do")).getByText("3/4")).toBeInTheDocument());

    act(() => channel.event("board.changed", { reason: "columns" }, { version: 12 }));
    await waitFor(() => expect(screen.queryByRole("region", { name: "Done", hidden: true })).not.toBeInTheDocument());
  });

  it("holds events while a card is being dragged and applies them on drop", async () => {
    const { channel } = await live();
    const card = within(column("To Do"))
      .getAllByRole("button")
      .find((element) => element.tagName === "LI" && element.textContent?.includes("Login page")) as HTMLElement;

    card.focus();
    fireEvent.keyDown(card, { key: " ", code: "Space" });
    await waitFor(() => expect(card.getAttribute("aria-pressed")).toBe("true"));

    act(() => channel.event("story.moved", moved(deploy, "todo", null), { version: 11 }));
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(titles("Done")).toEqual(["Deploy"]);

    fireEvent.keyDown(card, { key: " ", code: "Space" });
    await waitFor(() => expect(titles("Done")).toEqual([]));
    expect(titles("To Do")[0]).toBe("Deploy");
  });

  it("closes the open story deleted by a colleague, naming them", async () => {
    const { channel, user } = await live({
      routes: ["subtasks", "comments", "activity", "evidences"].map((section) => ({
        method: "GET",
        path: `${BASE}/stories/PRU-1/${section}`,
        body: [],
      })),
    });
    await user.click(within(column("To Do")).getByRole("button", { name: "Login page" }));
    await screen.findByRole("dialog", { name: "Story details: PRU-1" });

    act(() => channel.event("story.deleted", { storyId: login.id, key: "PRU-1" }, { version: 11, userId: "u-ana" }));

    await waitFor(() => expect(screen.queryByRole("dialog", { name: "Story details: PRU-1" })).not.toBeInTheDocument());
    expect(await screen.findByText("Ana deleted this story.")).toBeInTheDocument();
  });

  it("with a story open, takes a colleague's edit of another field, and asks which one stays when they edited the same one", async () => {
    const opened = { ...login, version: 1 };
    const theirPriority = { ...opened, priority: "HIGH" as const, version: 2, updatedAt: "2030-01-01T00:00:00Z" };
    const theirTitle = { ...theirPriority, title: "Their title", version: 3, updatedAt: "2030-01-02T00:00:00Z" };
    const { channel, user } = await live({
      start: board({ stories: [opened, reset, deploy], sync: { epoch: "e1", version: 10 } }),
      routes: [
        ...["subtasks", "comments", "activity", "evidences"].map((section) => ({ method: "GET", path: `${BASE}/stories/PRU-1/${section}`, body: [] })),
        { method: "GET", path: `${BASE}/stories/PRU-1`, answers: [{ body: theirPriority }, { body: theirTitle }] },
        {
          method: "PUT",
          path: `${BASE}/stories/PRU-1`,
          answers: [
            {
              status: 409,
              body: {
                code: "conflict",
                reason: "STORY_VERSION_CONFLICT",
                fields: {},
                conflict: { currentVersion: 3, current: theirTitle, conflicts: [{ field: "title", base: "Login page", current: "Their title", mine: "My title" }] },
              },
            },
            { body: { ...theirTitle, title: "My title", version: 4 } },
          ],
        },
      ],
    });
    await user.click(within(column("To Do")).getByRole("button", { name: "Login page" }));
    await screen.findByRole("dialog", { name: "Story details: PRU-1" });

    const title = screen.getByRole("textbox", { name: "Title" });
    await user.clear(title);
    await user.type(title, "My title");
    act(() => channel.event("story.updated", { storyId: login.id, key: "PRU-1", changed: ["priority"], version: 2 }, { version: 11, userId: "u-ana" }));
    expect(await screen.findByText(/Someone else changed Priority/)).toBeInTheDocument();
    expect(title).toHaveValue("My title");

    act(() => channel.event("story.updated", { storyId: login.id, key: "PRU-1", changed: ["title"], version: 3 }, { version: 12, userId: "u-ana" }));
    await waitFor(() => expect(requests(channel.fetch, "GET", `${BASE}/stories/PRU-1`)).toHaveLength(2));
    expect(title).toHaveValue("My title");

    await user.click(screen.getByRole("button", { name: "Save changes" }));
    const dialog = await screen.findByRole("dialog", { name: "Someone changed the same fields" });
    await user.click(within(dialog).getByRole("radio", { name: /^Mine/ }));
    await user.click(within(dialog).getByRole("button", { name: "Apply and save" }));

    await waitFor(() => expect(requests(channel.fetch, "PUT", `${BASE}/stories/PRU-1`)).toHaveLength(2));
    expect(requests(channel.fetch, "PUT", `${BASE}/stories/PRU-1`)[1].body).toMatchObject({ title: "My title", priority: "HIGH", version: 3 });
  });

  it("resumes from its position after a drop: replays what it missed, or reloads when the server says so", async () => {
    vi.spyOn(Math, "random").mockReturnValue(0);
    const after: Board = board({ stories: [login], sync: { epoch: "e2", version: 1 } });
    const { channel } = await live({
      routes: [
        { method: "GET", path: `${BASE}/board`, body: after },
        { method: "GET", path: `${BASE}/repositories`, body: [] },
      ],
    });
    act(() => channel.event("story.moved", moved(deploy, "todo", null), { version: 11 }));
    await waitFor(() => expect(titles("Done")).toEqual([]));
    const connections = () => channel.fetch.mock.calls.map(([url]) => String(url)).filter((url) => url.includes("/realtime"));
    expect(connections()[0]).toMatch(/&epoch=e1&since=10$/);

    act(() => channel.down());
    channel.up();
    await waitFor(() => expect(connections()).toHaveLength(2), { timeout: 3_000 });
    expect(connections()[1]).toMatch(/&epoch=e1&since=11$/);
    channel.push("presence.snapshot", { members: [] });
    channel.push("workspace.sync", { epoch: "e1", version: 12, resync: false, replayed: 1 });
    act(() => channel.event("story.deleted", { storyId: reset.id, key: "PRU-2" }, { version: 12 }));
    await waitFor(() => expect(titles("To Do")).toEqual(["Deploy", "Login page"]));
    expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(0);

    act(() => channel.down());
    channel.up();
    await waitFor(() => expect(connections()).toHaveLength(3), { timeout: 3_000 });
    expect(connections()[2]).toMatch(/&epoch=e1&since=12$/);
    channel.push("presence.snapshot", { members: [] });
    channel.push("workspace.sync", { epoch: "e2", version: 1, resync: true, replayed: 0 });
    await waitFor(() => expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(1));
    await waitFor(() => expect(titles("Done")).toEqual([]));
    expect(titles("To Do")).toEqual(["Login page"]);
  });

  it("warns that the board may be out of date after a long drop, until it has caught up", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.spyOn(Math, "random").mockReturnValue(1);
    const { channel } = await live();
    const warning = "The connection dropped, so this board may be out of date. It catches up as soon as the connection is back.";
    await elapse(100);

    act(() => channel.down());
    await elapse(STALE_BOARD_AFTER_MS - 1_000);
    expect(screen.queryByText(warning)).not.toBeInTheDocument();
    await elapse(1_500);
    expect(screen.getByText(warning)).toBeInTheDocument();

    channel.up();
    await elapse(30_000);
    channel.push("presence.snapshot", { members: [] });
    channel.push("workspace.sync", { epoch: "e1", version: 10, resync: false, replayed: 0 });
    await waitFor(() => expect(screen.queryByText(warning)).not.toBeInTheDocument());
    vi.useRealTimers();
  });

  it("reads the board again when it is shown after a long time hidden, and not after a short one", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const { channel } = await live({
      routes: [
        { method: "GET", path: `${BASE}/board`, body: board({ stories: [login], sync: { epoch: "e1", version: 10 } }) },
        { method: "GET", path: `${BASE}/repositories`, body: [] },
      ],
    });
    const visibility = (hidden: boolean) => {
      Object.defineProperty(document, "hidden", { configurable: true, get: () => hidden });
      document.dispatchEvent(new Event("visibilitychange"));
    };

    visibility(true);
    await elapse(HIDDEN_RELOAD_AFTER_MS - 5_000);
    visibility(false);
    await elapse(200);
    expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(0);

    visibility(true);
    await elapse(HIDDEN_RELOAD_AFTER_MS + 1_000);
    visibility(false);
    await waitFor(() => expect(requests(channel.fetch, "GET", `${BASE}/board`)).toHaveLength(1));
    await waitFor(() => expect(titles("To Do")).toEqual(["Login page"]));
    vi.useRealTimers();
    Object.defineProperty(document, "hidden", { configurable: true, get: () => false });
  });

  it("never warns when the channel never opened", async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    stubChannel({ status: 404 });
    renderWithProviders(
      <RealtimeProvider workspaceId="w1">
        <BoardView workspaceId="w1" canManageBoard initialBoard={initial} initialRepositories={[]} members={[]} sprints={[]} hasGithubToken={false} />
      </RealtimeProvider>,
    );

    await elapse(STALE_BOARD_AFTER_MS * 2);
    expect(screen.queryByText(/may be out of date/)).not.toBeInTheDocument();
    vi.useRealTimers();
  });

  it("keeps working as before when the channel never opens", async () => {
    const channel = stubChannel({ status: 404 });
    renderWithProviders(
      <RealtimeProvider workspaceId="w1">
        <BoardView workspaceId="w1" canManageBoard initialBoard={initial} initialRepositories={[]} members={[]} sprints={[]} hasGithubToken={false} />
      </RealtimeProvider>,
    );

    await waitFor(() => expect(requests(channel.fetch, "GET").length).toBeGreaterThan(0));
    expect(titles("To Do")).toEqual(["Login page", "Reset password"]);
  });
});
