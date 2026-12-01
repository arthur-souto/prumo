import { describe, expect, it } from "vitest";
import { readEvents, type RealtimeMessage } from "./sse";

function streamOf(...chunks: string[]) {
  const encoder = new TextEncoder();
  return new ReadableStream<Uint8Array>({
    start(controller) {
      for (const chunk of chunks) controller.enqueue(encoder.encode(chunk));
      controller.close();
    },
  });
}

async function read(...chunks: string[]) {
  const messages: RealtimeMessage[] = [];
  await readEvents(streamOf(...chunks), (message) => messages.push(message));
  return messages;
}

describe("readEvents", () => {
  it("reads each data event as a message", async () => {
    const messages = await read('data:{"type":"presence.snapshot","payload":{"members":[]}}\n\n', 'data: {"type":"presence.left","payload":{"userId":"u"}}\n\n');

    expect(messages).toEqual([
      { type: "presence.snapshot", payload: { members: [] } },
      { type: "presence.left", payload: { userId: "u" } },
    ]);
  });

  it("keeps the header the live board's events carry next to type and payload", async () => {
    const messages = await read('data:{"type":"story.deleted","epoch":"e1","version":7,"origin":null,"payload":{"storyId":"s"}}\n\n');

    expect(messages).toEqual([{ type: "story.deleted", epoch: "e1", version: 7, origin: null, payload: { storyId: "s" } }]);
  });

  it("joins an event split across chunks and accepts CRLF", async () => {
    const messages = await read('data:{"type":"presence.jo', 'ined","payload":{}}\r', "\n\r\n");

    expect(messages).toEqual([{ type: "presence.joined", payload: {} }]);
  });

  it("skips keep-alive comments, other fields and malformed data", async () => {
    const messages = await read(":keep-alive\n\n", "event:x\nid:1\n\n", "data:not json\n\n", 'data:{"payload":1}\n\n', 'data:{"type":"ok"}\n\n');

    expect(messages).toEqual([{ type: "ok", payload: null }]);
  });

  it("drops an event that is too large", async () => {
    const huge = `data:{"type":"big","payload":"${"x".repeat(70_000)}"}\n\n`;

    expect(await read(huge, 'data:{"type":"after"}\n\n')).toEqual([{ type: "after", payload: null }]);
  });
});
