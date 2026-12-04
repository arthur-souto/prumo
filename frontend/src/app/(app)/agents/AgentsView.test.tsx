import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import type { McpOverview } from "@/lib/board-types";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import { AgentsView } from "./AgentsView";

afterEach(() => router.reset());

const OVERVIEW: McpOverview = {
  tools: [{ name: "get_story", description: "Reads a story.", readOnly: true, parameters: [{ name: "key", required: true }, { name: "page", required: false }] }],
  connections: [
    { clientName: "claude-code", clientVersion: "2.1.0", tokenName: "laptop", tokenActive: true, lastConnectedAt: new Date().toISOString() },
    { clientName: "codex-mcp-client", clientVersion: null, tokenName: "old", tokenActive: false, lastConnectedAt: "2026-12-01T12:00:00Z" },
  ],
};

describe("AgentsView", () => {
  it("shows the address, who connected and the tools", () => {
    renderWithProviders(<AgentsView overview={OVERVIEW} />);

    expect(screen.getByTestId("mcp-endpoint")).toHaveTextContent(`${window.location.origin}/mcp`);
    expect(screen.getByRole("button", { name: "Claude Code, Active, laptop" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Codex, No access, old" })).toBeInTheDocument();
    expect(screen.getByText("get_story")).toBeInTheDocument();
    expect(screen.getByText("Parameters: key, page? (? = optional)")).toBeInTheDocument();
  });

  it("shows a connection's details when its agent is clicked, and closes them", async () => {
    const { user } = renderWithProviders(<AgentsView overview={OVERVIEW} />);

    await user.click(screen.getByRole("button", { name: /Claude Code/ }));
    const details = screen.getByRole("region", { name: "Connection details" });
    expect(details).toHaveTextContent("claude-code");
    expect(details).toHaveTextContent("2.1.0");
    expect(details).toHaveTextContent("Connected in the last 24 hours.");

    await user.keyboard("{Escape}");
    expect(screen.queryByRole("region", { name: "Connection details" })).not.toBeInTheDocument();
  });

  it("reloads the connections on request", async () => {
    const { user } = renderWithProviders(<AgentsView overview={{ tools: [], connections: [] }} />);

    expect(screen.getByText("No agent has connected with your tokens yet.")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Refresh" }));

    expect(router.refresh).toHaveBeenCalled();
  });

  it("says so when the server could not be read", () => {
    renderWithProviders(<AgentsView overview={null} />);

    expect(screen.getByText("Could not load the MCP server.")).toBeInTheDocument();
  });
});
