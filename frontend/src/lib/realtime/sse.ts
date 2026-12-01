/** One message of the real-time channel: `{ "type": "...", "payload": {...} }`. */
/** A message of the channel; the live board's events also carry their header (epoch, version, origin...) here. */
export type RealtimeMessage = { type: string; payload: unknown; [header: string]: unknown };

/** Longest event accepted from the stream; anything larger is a broken or hostile stream and is dropped. */
const MAX_EVENT_LENGTH = 64 * 1024;

/**
 * Reads a text/event-stream body and calls `onMessage` for each event whose data is a valid message. Comments
 * (keep-alives) and malformed events are skipped. Resolves when the stream ends; rejects if reading fails or aborts.
 */
export async function readEvents(body: ReadableStream<Uint8Array>, onMessage: (message: RealtimeMessage) => void) {
  const reader = body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  let data: string[] = [];

  function dispatch() {
    const text = data.join("\n");
    data = [];
    if (!text) return;

    try {
      const parsed = JSON.parse(text) as Partial<RealtimeMessage> | null;
      if (parsed && typeof parsed.type === "string") onMessage({ ...parsed, type: parsed.type, payload: parsed.payload ?? null });
    } catch {
      /* not JSON: ignore the event */
    }
  }

  function line(raw: string) {
    if (raw === "") {
      dispatch();
    } else if (raw.startsWith("data:")) {
      data.push(raw.slice(raw.startsWith("data: ") ? 6 : 5));
      if (data.reduce((length, part) => length + part.length, 0) > MAX_EVENT_LENGTH) data = [];
    }
    /* comments (":"), "event:", "id:" and "retry:" lines carry nothing the client uses */
  }

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });

      let end = buffer.search(/\r\n|\r|\n/);
      while (end >= 0) {
        line(buffer.slice(0, end));
        buffer = buffer.slice(buffer[end] === "\r" && buffer[end + 1] === "\n" ? end + 2 : end + 1);
        end = buffer.search(/\r\n|\r|\n/);
      }

      if (buffer.length > MAX_EVENT_LENGTH) buffer = "";
    }
  } finally {
    reader.releaseLock();
  }
}
