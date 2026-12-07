import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import type { ActivityEntry } from "@/lib/board-types";
import { mockFetch } from "@/test/fetch";
import { renderWithProviders } from "@/test/render";
import { ActivityFeed } from "./ActivityFeed";

function entry(overrides: Partial<ActivityEntry>): ActivityEntry {
  return {
    id: "a1",
    type: "STORY_MOVED",
    source: "USER",
    actorId: "u1",
    actorName: "Ada",
    actorAvatarUrl: null,
    subtaskKey: null,
    from: "To Do",
    to: "In Progress",
    createdAt: "2026-12-01T12:00:00Z",
    ...overrides,
  };
}

describe("ActivityFeed", () => {
  it("shows the picture of the person behind each entry, and the initials when there is none", async () => {
    mockFetch([
      {
        method: "GET",
        path: "/api/workspaces/w1/stories/PRU-1/activity",
        body: [entry({ id: "a1", actorAvatarUrl: "/api/v1/avatars/ada" }), entry({ id: "a2", actorId: "u2", actorName: "Bob" })],
      },
    ]);

    renderWithProviders(<ActivityFeed workspaceId="w1" scope="stories/PRU-1" version="1" />);

    expect(await screen.findByRole("img", { name: "Ada" })).toHaveAttribute("src", "/api/v1/avatars/ada");
    expect(screen.getByRole("img", { name: "Bob" })).not.toHaveAttribute("src");
  });

  it("shows the old and the new title of a renamed story, from an agent or a person", async () => {
    mockFetch([
      {
        method: "GET",
        path: "/api/workspaces/w1/stories/PRU-1/activity",
        body: [
          entry({ id: "a1", type: "STORY_RENAMED", source: "AGENT", from: "Login", to: "Login with GitHub" }),
          entry({ id: "a2", type: "STORY_RENAMED", actorId: "u2", actorName: "Bob", from: "Old", to: "New" }),
        ],
      },
    ]);

    renderWithProviders(<ActivityFeed workspaceId="w1" scope="stories/PRU-1" version="1" />);

    expect(await screen.findByText(/changed the title from “Login” to “Login with GitHub”/)).toBeInTheDocument();
    expect(screen.getByText(/changed the title from “Old” to “New”/)).toBeInTheDocument();
  });

  it("names the person behind a change made by an agent and marks it, unlike a person's own change", async () => {
    mockFetch([
      {
        method: "GET",
        path: "/api/workspaces/w1/stories/PRU-1/activity",
        body: [entry({ id: "a1", source: "AGENT", actorName: "Ada" }), entry({ id: "a2", actorId: "u2", actorName: "Bob" })],
      },
    ]);

    renderWithProviders(<ActivityFeed workspaceId="w1" scope="stories/PRU-1" version="1" />);

    expect(await screen.findByText("Ada")).toBeInTheDocument();
    expect(screen.getAllByTitle("Made by an AI agent")).toHaveLength(1);
    expect(screen.getByText("Bob")).toBeInTheDocument();
  });
});
