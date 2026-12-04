import type { Metadata } from "next";
import { requireUser } from "@/lib/session";
import { getGithubConnection, listPersonalAccessTokens } from "@/lib/workspaces";
import { getT } from "@/i18n/server";
import styles from "../workspaces/[id]/workspace.module.css";
import { GithubTokenSettings } from "./GithubTokenSettings";
import { PasswordSettings } from "./PasswordSettings";
import { PersonalAccessTokenSettings } from "./PersonalAccessTokenSettings";
import { ProfileSettings } from "./ProfileSettings";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.settings") };
}

type SettingsPageProps = {
  searchParams: Promise<{ refreshed?: string }>;
};

export default async function SettingsPage({ searchParams }: SettingsPageProps) {
  const { refreshed } = await searchParams;
  const user = await requireUser("/settings", refreshed);
  const [connection, tokens] = await Promise.all([getGithubConnection(), listPersonalAccessTokens()]);
  const { t } = await getT();

  return (
    <div className={styles.page}>
      <h1 className={styles.title}>{t("settings.title")}</h1>
      <div className={styles.grid}>
        <ProfileSettings name={user.name} email={user.email} avatarUrl={user.avatarUrl} />
        <PasswordSettings hasPassword={user.hasPassword} />
        <GithubTokenSettings connection={connection} />
        <PersonalAccessTokenSettings tokens={tokens} />
      </div>
    </div>
  );
}
