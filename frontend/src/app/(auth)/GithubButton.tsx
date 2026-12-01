import { GithubIcon } from "@/components/ui/GithubIcon";
import buttonStyles from "@/components/ui/Button.module.css";

export function GithubButton({ label, next = "/" }: { label: string; next?: string }) {
  return (
    <a
      href={next === "/" ? "/api/auth/github" : `/api/auth/github?next=${encodeURIComponent(next)}`}
      className={`${buttonStyles.button} ${buttonStyles.default} ${buttonStyles.full}`}
      style={{ textDecoration: "none" }}
    >
      <GithubIcon />
      <span>{label}</span>
    </a>
  );
}
