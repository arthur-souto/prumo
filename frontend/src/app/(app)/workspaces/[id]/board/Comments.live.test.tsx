import { act, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { requests } from "@/test/fetch";
import { stubChannel } from "@/test/realtime";
import { renderWithProviders } from "@/test/render";
import { RealtimeProvider } from "@/lib/realtime/RealtimeProvider";
import type { Comment } from "@/lib/board-types";
import { Comments } from "./Comments";

const BASE = "/api/workspaces/w1";

function comment(id: string, body: string, authorId = "u-ana", mine = false): Comment {
  return { id, authorId, authorName: authorId === "u-me" ? "Me" : "Ana", authorAvatarUrl: null, subtaskKey: null, body, createdAt: "2026-12-01T10:00:00Z", editedAt: null, mine };
}

function data(item: Comment) {
  const shared: Partial<Comment> = { ...item };
  delete shared.mine;
  return shared;
}

async function live(initial: Comment[], refetched: Comment[] = initial) {
  const channel = stubChannel({
    routes: [{ method: "GET", path: `${BASE}/stories/PRU-1/comments`, answers: [{ body: initial }, { body: refetched }] }],
  });
  const view = renderWithProviders(
    <RealtimeProvider workspaceId="w1" userId="u-me">
      <Comments workspaceId="w1" scope="stories/PRU-1" />
    </RealtimeProvider>,
  );
  await screen.findByText(initial[0]?.body ?? "No comments yet. Start the conversation.");
  const session = new URL(String(channel.fetch.mock.calls.find(([url]) => String(url).includes("/realtime"))?.[0]), "http://localhost")
    .searchParams.get("sessionId");
  return { channel, session, ...view };
}

const change = (item: Comment) => ({ commentId: item.id, storyKey: "PRU-1", subtaskKey: null, comment: data(item) });

describe("Comments, live", () => {
  it("shows a colleague's new comment without touching the draft, and skips this tab's own", async () => {
    const { channel, session, user } = await live([comment("c1", "First")]);
    await user.type(screen.getByRole("textbox", { name: "New comment" }), "Half written");

    act(() => channel.event("comment.created", change(comment("c2", "From Ana")), { version: 1 }));
    act(() => channel.event("comment.created", change(comment("c3", "Mine, from here", "u-me")), { version: 2, origin: session }));
    act(() => channel.event("comment.created", { ...change(comment("c4", "Other story")), storyKey: "PRU-9" }, { version: 3 }));

    expect(await screen.findByText("From Ana")).toBeInTheDocument();
    expect(screen.queryByText("Mine, from here")).not.toBeInTheDocument();
    expect(screen.queryByText("Other story")).not.toBeInTheDocument();
    expect(screen.getByRole("textbox", { name: "New comment" })).toHaveValue("Half written");
  });

  it("knows the person's comments from their other tabs as theirs", async () => {
    const { channel } = await live([comment("c1", "First")]);

    act(() => channel.event("comment.created", change(comment("c2", "From my laptop", "u-me")), { version: 1, origin: "other-tab", userId: "u-me" }));

    const item = (await screen.findByText("From my laptop")).closest("li") as HTMLElement;
    expect(within(item).getByRole("button", { name: "Edit comment" })).toBeInTheDocument();
  });

  it("keeps what is being typed in the editor when that comment changes elsewhere, and closes it when it is deleted", async () => {
    const mine = comment("c1", "Original", "u-me", true);
    const { channel, user } = await live([mine]);
    await user.click(screen.getByRole("button", { name: "Edit comment" }));
    const editor = screen.getByRole("textbox", { name: "Edit comment" });
    await user.clear(editor);
    await user.type(editor, "My new words");

    act(() => channel.event("comment.updated", change({ ...mine, body: "Changed in another tab", editedAt: "2026-12-01T11:00:00Z" }), { version: 1, origin: "other-tab", userId: "u-me" }));
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(screen.getByRole("textbox", { name: "Edit comment" })).toHaveValue("My new words");

    act(() => channel.event("comment.deleted", { commentId: "c1", storyKey: "PRU-1", subtaskKey: null, comment: null }, { version: 2, origin: "other-tab", userId: "u-me" }));

    await waitFor(() => expect(screen.queryByRole("textbox", { name: "Edit comment" })).not.toBeInTheDocument());
    expect(screen.queryByText("Original")).not.toBeInTheDocument();
    expect(await screen.findByText("The comment you were editing was deleted.")).toBeInTheDocument();
  });

  it("reads the list again when a comment came without its text (too large)", async () => {
    const { channel } = await live([comment("c1", "First")], [comment("c1", "First"), comment("c2", "A very long one")]);

    act(() => channel.event("comment.created", { commentId: "c2", storyKey: "PRU-1", subtaskKey: null, comment: null }, { version: 1 }));

    expect(await screen.findByText("A very long one")).toBeInTheDocument();
    expect(requests(channel.fetch, "GET", `${BASE}/stories/PRU-1/comments`)).toHaveLength(2);
  });
});
