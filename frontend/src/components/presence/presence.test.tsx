import { act, screen, within } from "@testing-library/react";
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import type { ReactNode } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { RealtimeProvider } from "@/lib/realtime/RealtimeProvider";
import { PresenceProvider, type PresenceMember } from "@/lib/realtime/presence";
import { router } from "@/test/navigation";
import { stubChannel } from "@/test/realtime";
import { renderWithProviders } from "@/test/render";
import { MAX_AVATARS, PresenceAvatars } from "./PresenceAvatars";
import { EditingNotice } from "./EditingNotice";
import { AlsoViewing, CardViewers } from "./StoryViewers";

function person(name: string, viewing: string[] = []): PresenceMember {
  return { userId: `u-${name.toLowerCase()}`, name, avatarUrl: null, viewing, editing: [] };
}

/** Renders inside the real providers, then delivers a snapshot with `members` on the stubbed channel. */
async function withOnline(ui: ReactNode, members: PresenceMember[], locale: "en" | "pt" = "en") {
  const channel = stubChannel();
  const view = renderWithProviders(
    <RealtimeProvider workspaceId="w1">
      <PresenceProvider workspaceId="w1">{ui}</PresenceProvider>
    </RealtimeProvider>,
    { locale },
  );
  await vi.waitFor(() => expect(channel.fetch).toHaveBeenCalled());
  act(() => channel.push("presence.snapshot", { members }));
  return { ...view, channel };
}

describe("PresenceAvatars", () => {
  beforeEach(() => router.reset());

  it("renders nothing when nobody else is online", async () => {
    await withOnline(<PresenceAvatars />, []);

    await act(async () => undefined);
    expect(screen.queryByRole("group")).not.toBeInTheDocument();
    expect(screen.queryByRole("img")).not.toBeInTheDocument();
  });

  it("shows each person with an accessible group label listing everyone", async () => {
    await withOnline(<PresenceAvatars />, [person("Bruno"), person("Ana"), person("Carla")]);

    const group = await screen.findByRole("group", { name: "3 people online: Ana, Bruno, and Carla" });
    expect(within(group).getAllByRole("img").map((image) => image.getAttribute("aria-label"))).toEqual(["Ana", "Bruno", "Carla"]);
  });

  it("speaks Portuguese", async () => {
    await withOnline(<PresenceAvatars />, [person("Ana"), person("Bruno")], "pt");

    expect(await screen.findByRole("group", { name: "2 pessoas online: Ana e Bruno" })).toBeInTheDocument();
  });

  it("folds everyone past five into an accessible +N", async () => {
    const names = ["Ana", "Bruno", "Carla", "Davi", "Eva", "Fabio", "Gil"];
    await withOnline(<PresenceAvatars />, names.map((name) => person(name)));

    const group = await screen.findByRole("group", { name: /^7 people online/ });
    const more = within(group).getByRole("img", { name: "2 more people online: Fabio and Gil" });
    expect(more).toHaveTextContent("+2");
    expect(more).toHaveAttribute("tabindex", "0");
    expect(within(group).getAllByRole("img")).toHaveLength(MAX_AVATARS + 1);
  });

  it("shows the name in a tooltip on keyboard focus", async () => {
    const { user } = await withOnline(<PresenceAvatars />, [person("Ana")]);
    await screen.findByRole("group");

    await user.tab();

    expect(await screen.findByRole("tooltip")).toHaveTextContent("Ana");
  });
});

describe("story viewers", () => {
  beforeEach(() => router.reset());

  it("the card shows who has the story open, and nothing for other stories", async () => {
    await withOnline(
      <>
        <CardViewers storyKey="PRU-1" />
        <div data-testid="other">
          <CardViewers storyKey="PRU-2" />
        </div>
      </>,
      [person("Ana", ["PRU-1"]), person("Bruno", ["PRU-1", "PRU-3"])],
    );

    expect(await screen.findByRole("img", { name: "Ana and Bruno are viewing this story" })).toBeInTheDocument();
    expect(screen.getByTestId("other")).toBeEmptyDOMElement();
  });

  it("the open story says who else is viewing it, one or several", async () => {
    await withOnline(<AlsoViewing storyKey="pru-1" />, [person("Ana", ["PRU-1"])]);
    expect(await screen.findByRole("status")).toHaveTextContent("Ana is also viewing this story");
  });

  it("past three names the open story says how many more", async () => {
    const names = ["Ana", "Bruno", "Carla", "Davi", "Eva"];
    await withOnline(<AlsoViewing storyKey="PRU-1" />, names.map((name) => person(name, ["PRU-1"])), "pt");

    expect(await screen.findByRole("status")).toHaveTextContent("Ana, Bruno, Carla e mais 2 também estão vendo esta história");
  });

  it("shows nothing outside a workspace", () => {
    renderWithProviders(<AlsoViewing storyKey="PRU-1" />);

    expect(screen.queryByRole("status")).not.toBeInTheDocument();
  });
});

describe("reduced motion", () => {
  it("every animated presence element stops animating when the system asks for less motion", () => {
    const css = readFileSync(resolve(process.cwd(), "src/components/presence/presence.module.css"), "utf8");
    const animated = [...css.matchAll(/\.(\w+)\s*\{[^}]*animation:\s*appear/g)].map((match) => match[1]);
    const reduced = /@media \(prefers-reduced-motion: reduce\) \{([\s\S]*?)\n\}/.exec(css)?.[1] ?? "";

    expect(animated.length).toBeGreaterThan(0);
    for (const name of animated) expect(reduced).toContain(`.${name}`);
    expect(reduced).toContain("animation: none");
  });
});

describe("without a channel", () => {
  afterEach(() => vi.useRealTimers());

  it("nothing breaks and nobody is shown when the channel cannot connect", async () => {
    vi.stubGlobal("fetch", vi.fn(async () => {
      throw new TypeError("fetch failed");
    }));

    const { container } = renderWithProviders(
      <RealtimeProvider workspaceId="w1">
        <PresenceProvider workspaceId="w1">
          <p>Board</p>
          <PresenceAvatars />
          <AlsoViewing storyKey="PRU-1" />
        </PresenceProvider>
      </RealtimeProvider>,
    );

    await act(async () => undefined);
    expect(container).toHaveTextContent(/^Board$/);
  });
});

describe("EditingNotice", () => {
  const typing = (name: string, field: "title" | "description", storyKey = "PRU-1"): PresenceMember => ({ ...person(name, [storyKey]), editing: [{ storyKey, field }] });

  it("says who is editing that field of that story, and nothing for another field or story", async () => {
    await withOnline(
      <>
        <EditingNotice storyKey="pru-1" field="description" />
        <EditingNotice storyKey="PRU-1" field="title" />
        <EditingNotice storyKey="PRU-2" field="description" />
      </>,
      [typing("Ana", "description")],
    );

    expect(await screen.findByText("Ana is editing the description")).toBeInTheDocument();
    expect(screen.getAllByRole("status")).toHaveLength(1);
  });

  it("names several people, in the reader's language", async () => {
    await withOnline(<EditingNotice storyKey="PRU-1" field="description" />, [typing("Ana", "description"), typing("Bruno", "description")], "pt");

    expect(await screen.findByText("Ana e Bruno estão editando a descrição")).toBeInTheDocument();
  });
});
