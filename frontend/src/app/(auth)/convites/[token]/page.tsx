import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { getT } from "@/i18n/server";
import { lookupInvite } from "@/lib/invites";
import { getSession } from "@/lib/session";
import { InviteAccept } from "./InviteAccept";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.invite") };
}

type InvitePageProps = {
  params: Promise<{ token: string }>;
  searchParams: Promise<{ refreshed?: string }>;
};

export default async function InvitePage({ params, searchParams }: InvitePageProps) {
  const { token } = await params;
  const { refreshed } = await searchParams;
  const path = `/convites/${encodeURIComponent(token)}`;
  const [session, lookup] = await Promise.all([getSession(), lookupInvite(token)]);

  if (session.kind === "expired" && !refreshed) {
    redirect(`/api/auth/refresh?next=${encodeURIComponent(path)}`);
  }

  return (
    <InviteAccept
      token={token}
      path={path}
      lookup={lookup}
      user={session.kind === "authenticated" ? { name: session.user.name, email: session.user.email } : null}
    />
  );
}
