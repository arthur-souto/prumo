import { backendFetch, jsonRequest } from "./backend";
import type { InvitePreview } from "./invite-types";

export type InviteLookup = { kind: "found"; invite: InvitePreview } | { kind: "notFound" } | { kind: "unavailable" };

/** Public: no session needed. The token goes in the body, never in the backend URL. */
export async function lookupInvite(token: string): Promise<InviteLookup> {
  const response = await backendFetch("/api/v1/public/invites/lookup", jsonRequest({ token })).catch(() => null);

  if (!response || response.status >= 500) {
    return { kind: "unavailable" };
  }

  if (!response.ok) {
    return { kind: "notFound" };
  }

  return { kind: "found", invite: (await response.json()) as InvitePreview };
}
