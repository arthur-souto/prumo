"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Alert } from "@/components/ui/Alert";
import { Button } from "@/components/ui/Button";
import buttonStyles from "@/components/ui/Button.module.css";
import { useToast } from "@/components/ui/Toast";
import { dateLocale } from "@/i18n/core";
import { errorMessage, useI18n } from "@/i18n/client";
import { sendJson } from "@/lib/client";
import type { AcceptedInvite } from "@/lib/invite-types";
import type { InviteLookup } from "@/lib/invites";
import { withNext } from "@/lib/next-path";
import { formatDate } from "@/lib/workspace-types";
import styles from "./invite.module.css";

/** Why an invite cannot be used. The first four come from the invite's state or the accept call; the rest from the lookup. */
type Problem = "EXPIRED" | "REVOKED" | "ALREADY_USED" | "EMAIL_MISMATCH" | "NOT_FOUND" | "UNAVAILABLE";

type InviteAcceptProps = {
  token: string;
  path: string;
  lookup: InviteLookup;
  user: { name: string; email: string } | null;
};

const STATE_PROBLEMS = { EXPIRED: "EXPIRED", REVOKED: "REVOKED", ACCEPTED: "ALREADY_USED" } as const;
const ACCEPT_PROBLEMS: readonly string[] = ["EXPIRED", "REVOKED", "ALREADY_USED", "EMAIL_MISMATCH"];

function initialProblem(lookup: InviteLookup): Problem | undefined {
  if (lookup.kind === "notFound") return "NOT_FOUND";
  if (lookup.kind === "unavailable") return "UNAVAILABLE";
  return lookup.invite.state === "PENDING" ? undefined : STATE_PROBLEMS[lookup.invite.state];
}

export function InviteAccept({ token, path, lookup, user }: InviteAcceptProps) {
  const { t, locale } = useI18n();
  const router = useRouter();
  const toast = useToast();
  const [problem, setProblem] = useState<Problem | undefined>(initialProblem(lookup));
  const [accepting, setAccepting] = useState(false);
  const [error, setError] = useState<string>();
  const invite = lookup.kind === "found" ? lookup.invite : null;
  const inviter = invite?.invitedByName ?? t("inviteAccept.someone");

  async function onAccept() {
    setAccepting(true);
    setError(undefined);

    const result = await sendJson<AcceptedInvite>("/api/invites/accept", "POST", { token });

    if (result.ok && result.data) {
      if (result.data.alreadyMember) {
        toast({ tone: "info", title: t("inviteAccept.alreadyMember") });
      }
      router.replace(`/workspaces/${result.data.workspaceId}/board`);
      router.refresh();
      return;
    }

    setAccepting(false);

    if (result.reason && ACCEPT_PROBLEMS.includes(result.reason)) {
      setProblem(result.reason as Problem);
    } else if (result.status === 404) {
      setProblem("NOT_FOUND");
    } else {
      setError(errorMessage(t, result.code));
    }
  }

  async function onSwitchAccount() {
    await sendJson("/api/auth/logout", "POST");
    window.location.assign(withNext("/login", path));
  }

  if (problem) {
    return (
      <div className={styles.box}>
        <h1 className={styles.title}>{t(`inviteAccept.problems.${problem}.title`)}</h1>
        <p className={styles.text}>
          {t(`inviteAccept.problems.${problem}.text`, {
            name: inviter,
            workspace: invite?.workspaceName ?? "",
            date: invite ? formatDate(invite.expiresAt, dateLocale(locale)) : "",
            email: user?.email ?? "",
          })}
        </p>
        <div className={styles.actions}>
          {problem === "EMAIL_MISMATCH" ? (
            <Button appearance="primary" fullWidth onClick={() => void onSwitchAccount()}>
              {t("inviteAccept.switchAccount")}
            </Button>
          ) : null}
          <Link href="/" className={`${buttonStyles.button} ${buttonStyles.secondary} ${buttonStyles.full}`}>
            {t(user ? "inviteAccept.toWorkspaces" : "inviteAccept.toHome")}
          </Link>
        </div>
      </div>
    );
  }

  if (!invite) {
    return null;
  }

  return (
    <div className={styles.box}>
      <h1 className={styles.title}>{t("inviteAccept.title", { workspace: invite.workspaceName })}</h1>
      <p className={styles.text}>{t("inviteAccept.lead", { name: inviter, workspace: invite.workspaceName })}</p>
      <dl className={styles.details}>
        <dt>{t("inviteAccept.workspace")}</dt>
        <dd>{invite.workspaceName}</dd>
        <dt>{t("inviteAccept.role")}</dt>
        <dd>{t(`workspaces.roles.${invite.role}`)}</dd>
        <dt>{t("inviteAccept.invitedBy")}</dt>
        <dd>{inviter}</dd>
        <dt>{t("inviteAccept.validUntil")}</dt>
        <dd>{formatDate(invite.expiresAt, dateLocale(locale))}</dd>
      </dl>
      {error ? <Alert>{error}</Alert> : null}
      {user ? (
        <div className={styles.actions}>
          <p className={styles.signedIn}>{t("inviteAccept.signedInAs", { email: user.email })}</p>
          <Button appearance="primary" fullWidth loading={accepting} onClick={() => void onAccept()}>
            {t("inviteAccept.accept")}
          </Button>
        </div>
      ) : (
        <div className={styles.actions}>
          <p className={styles.signedIn}>{t("inviteAccept.signInFirst")}</p>
          <Link href={withNext("/login", path)} className={`${buttonStyles.button} ${buttonStyles.primary} ${buttonStyles.full}`}>
            {t("inviteAccept.login")}
          </Link>
          <Link href={withNext("/register", path)} className={`${buttonStyles.button} ${buttonStyles.secondary} ${buttonStyles.full}`}>
            {t("inviteAccept.register")}
          </Link>
        </div>
      )}
    </div>
  );
}
