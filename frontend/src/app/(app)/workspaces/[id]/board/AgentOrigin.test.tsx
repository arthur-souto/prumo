import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { renderWithProviders } from "@/test/render";
import { AgentOrigin } from "./AgentOrigin";

describe("AgentOrigin", () => {
  it("shows the badge with its text next to a status the agent changed", () => {
    renderWithProviders(<AgentOrigin action="status" />);

    expect(screen.getByText("via agent")).toBeInTheDocument();
    expect(screen.getByTitle("Updated by an AI agent")).toBeInTheDocument();
  });

  it("shows only an icon with an accessible name on a card the agent moved", () => {
    renderWithProviders(<AgentOrigin compact action="column" />);

    expect(screen.getByRole("img", { name: "Moved by an AI agent" })).toBeInTheDocument();
    expect(screen.queryByText("via agent")).not.toBeInTheDocument();
  });

  it("describes a change in the history without saying whether it was a move or a status", () => {
    renderWithProviders(<AgentOrigin action="change" />);

    expect(screen.getByTitle("Made by an AI agent")).toBeInTheDocument();
  });
});
