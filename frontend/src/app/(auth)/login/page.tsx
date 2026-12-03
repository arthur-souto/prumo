import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { getT } from "@/i18n/server";
import { isGithubLoginAvailable } from "@/lib/auth-providers";
import type { MessageKey } from "@/i18n/en";
import { getSession, safeRedirectPath, withNext } from "@/lib/session";
import { GithubButton } from "../GithubButton";
import styles from "../AuthForm.module.css";
import { LoginForm } from "./LoginForm";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.login") };
}

const OAUTH_ERRORS = [
  "email_already_registered",
  "email_unavailable",
  "account_disabled",
  "oauth_failed",
  "unsupported_provider",
];

type LoginPageProps = {
  searchParams: Promise<{ error?: string; next?: string }>;
};

export default async function LoginPage({ searchParams }: LoginPageProps) {
  const { error, next: requested } = await searchParams;
  const next = safeRedirectPath(requested);

  if ((await getSession()).kind === "authenticated") {
    redirect(next);
  }

  const { t } = await getT();
  const github = await isGithubLoginAvailable();
  const oauthError = error ? t(`auth.oauth.${OAUTH_ERRORS.includes(error) ? error : "oauth_failed"}` as MessageKey) : undefined;

  return (
    <>
      <h1 className={styles.title}>{t("auth.login.title")}</h1>
      <LoginForm oauthError={oauthError} next={next} />
      {github && (
        <>
          <div className={styles.divider}>{t("auth.or")}</div>
          <GithubButton label={t("auth.login.github")} next={next} />
        </>
      )}
      <p className={styles.switch}>
        {t("auth.login.newHere")} <Link href={withNext("/register", next)}>{t("auth.login.createAccount")}</Link>
      </p>
    </>
  );
}
