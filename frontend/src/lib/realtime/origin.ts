/**
 * This tab's id on the real-time channel, sent with every change as `X-Prumo-Session` so the live board can tell its
 * own changes apart (the events they cause come back with that `origin`). It is only a hint: the server never uses it
 * as identity. Set by RealtimeProvider while a workspace is open; null otherwise, and then nothing is sent.
 */
export const ORIGIN_HEADER = "X-Prumo-Session";

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

let current: string | null = null;

export function setOriginSession(sessionId: string | null) {
  current = sessionId;
}

export function originSession(): string | null {
  return current;
}

/** The header to add to a change, or none. */
export function originHeaders(): Record<string, string> {
  return current ? { [ORIGIN_HEADER]: current } : {};
}

/** The value when it is a UUID, for the route handlers that pass it on; null for anything else. */
export function validOrigin(value: string | null | undefined): string | null {
  return value && UUID.test(value) ? value : null;
}
