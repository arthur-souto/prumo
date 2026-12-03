import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { createTranslator, messagesFor } from "@/i18n/core";
import { topics } from "./content";

vi.mock("@/i18n/server", () => ({ getT: async () => ({ locale: "pt", t: createTranslator(messagesFor("pt")) }) }));
vi.mock("@/lib/session", () => ({ requireUser: async () => ({}) }));

const { default: DocsPage } = await import("./page");
const { HomeTips } = await import("../(home)/HomeTips");

describe("documentation", () => {
  it("lists every topic with a matching anchor", async () => {
    const { container } = render(await DocsPage({ searchParams: Promise.resolve({}) }));

    for (const topic of topics.pt) {
      expect(screen.getByRole("link", { name: topic.title })).toHaveAttribute("href", `#${topic.id}`);
      expect(container.querySelector(`section#${topic.id}`)).toBeInTheDocument();
    }
  });

  it("keeps the same topics in both languages", () => {
    expect(topics.en.map((topic) => topic.id)).toEqual(topics.pt.map((topic) => topic.id));
  });

  it("points every tip at an existing topic", async () => {
    render(await HomeTips());

    const anchors = screen.getAllByRole("link").map((link) => link.getAttribute("href")!.split("#")[1]).filter(Boolean);
    expect(anchors).toHaveLength(4);
    anchors.forEach((anchor) => expect(topics.pt.map((topic) => topic.id)).toContain(anchor));
  });
});
