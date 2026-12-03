import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { getT } from "@/i18n/server";
import { isGithubLoginAvailable } from "@/lib/auth-providers";
import { getSession, safeRedirectPath, withNext } from "@/lib/session";
import { GithubButton } from "../GithubButton";
import styles from "../AuthForm.module.css";
import { RegisterForm } from "./RegisterForm";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getT();
  return { title: t("meta.register") };
}

type RegisterPageProps = {
  searchParams: Promise<{ next?: string }>;
};

export default async function RegisterPage({ searchParams }: RegisterPageProps) {
  const next = safeRedirectPath((await searchParams).next);

  if ((await getSession()).kind === "authenticated") {
    redirect(next);
  }

  const { t } = await getT();
  const github = await isGithubLoginAvailable();

  return (
    <>
      <h1 className={styles.title}>{t("auth.register.title")}</h1>
      <RegisterForm next={next} />
      {github && (
        <>
          <div className={styles.divider}>{t("auth.or")}</div>
          <GithubButton label={t("auth.register.github")} next={next} />
        </>
      )}
      <p className={styles.switch}>
        {t("auth.register.haveAccount")} <Link href={withNext("/login", next)}>{t("auth.register.login")}</Link>
      </p>
    </>
  );
}
