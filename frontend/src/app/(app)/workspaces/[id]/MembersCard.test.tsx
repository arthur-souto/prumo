import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { createTranslator, messagesFor } from "@/i18n/core";

vi.mock("@/i18n/server", () => ({ getT: async () => ({ locale: "en", t: createTranslator(messagesFor("en")) }) }));

const { MembersCard } = await import("./MembersCard");

describe("MembersCard", () => {
  it("explains every role and highlights the viewer's", async () => {
    render(await MembersCard({ role: "MEMBER" }));

    expect(screen.getByRole("heading", { name: "What each role can do" })).toBeInTheDocument();
    const mine = screen.getByText("Your role").closest("[aria-current]");
    expect(mine).toHaveTextContent("Member");
    expect(mine).toHaveTextContent("Works on the board");
    expect(screen.getByText(/Everything in the workspace, including deleting it/)).toBeInTheDocument();
    expect(screen.getByText(/Manages the workspace/)).toBeInTheDocument();
  });
});
