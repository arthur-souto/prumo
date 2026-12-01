export type InviteRole = "ADMIN" | "MEMBER" | "VIEWER";

export type InviteState = "PENDING" | "ACCEPTED" | "REVOKED" | "EXPIRED";

export type Invite = {
  id: string;
  email: string | null;
  role: InviteRole;
  state: InviteState;
  invitedById: string | null;
  invitedByName: string | null;
  createdAt: string;
  expiresAt: string;
};

/** What creating an invite or generating a new link returns. The token exists only here, never in the list. */
export type IssuedInvite = {
  invite: Invite;
  token: string;
};

/** The link is built by the front end with its own address, so it works on localhost, the local network or a domain. */
export function inviteLink(origin: string, token: string) {
  return `${origin}/convites/${encodeURIComponent(token)}`;
}

/** What the invite link shows before login. */
export type InvitePreview = {
  workspaceName: string;
  role: InviteRole;
  invitedByName: string | null;
  state: InviteState;
  expiresAt: string;
};

export type AcceptedInvite = {
  workspaceId: string;
  role: "OWNER" | InviteRole;
  alreadyMember: boolean;
};
