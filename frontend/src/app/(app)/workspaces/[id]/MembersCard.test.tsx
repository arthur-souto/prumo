import { render, screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { createTranslator, messagesFor } from "@/i18n/core";
import { member } from "@/test/fixtures";

vi.mock("@/i18n/server", () => ({ getT: async () => ({ locale: "en", t: createTranslator(messagesFor("en")) }) }));

const { MembersCard } = await import("./MembersCard");

describe("MembersCard", () => {
  const members = [
    member({ id: "u3", name: "Zoe", role: "MEMBER" }),
    member({ id: "u2", name: "Bob", role: "ADMIN", avatarUrl: "/api/v1/avatars/b" }),
    member({ id: "u1", name: "Ana", role: "OWNER" }),
    member({ id: "u4", name: "Ada", role: "MEMBER" }),
  ];

  it("lists everyone by role, marks the viewer and shows the pictures", async () => {
    render(await MembersCard({ members, userId: "u4", role: "MEMBER" }));

    expect(screen.getByRole("heading", { name: "Members (4)" })).toBeInTheDocument();
    const rows = screen.getAllByRole("listitem");
    expect(rows.map((row) => within(row).getByRole("img").getAttribute("aria-label") ?? within(row).getByRole("img").getAttribute("alt"))).toEqual(["Ana", "Bob", "Ada", "Zoe"]);
    expect(within(rows[0]).getByText("Owner")).toBeInTheDocument();
    expect(within(rows[2]).getByText("(you)")).toBeInTheDocument();
    expect(screen.getAllByText("(you)")).toHaveLength(1);
    expect(within(rows[1]).getByRole("img", { name: "Bob" })).toHaveAttribute("src", "/api/v1/avatars/b");
  });

  it("explains every role and highlights the viewer's", async () => {
    render(await MembersCard({ members, userId: "u4", role: "MEMBER" }));

    const mine = screen.getByText("Your role").closest("[aria-current]");
    expect(mine).toHaveTextContent("Member");
    expect(mine).toHaveTextContent("Works on the board");
    expect(screen.getByText(/Everything in the workspace, including deleting it/)).toBeInTheDocument();
    expect(screen.getByText(/Manages the workspace/)).toBeInTheDocument();
  });
});
