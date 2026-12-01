import type { NextRequest } from "next/server";
import { NEXT_COOKIE } from "@/lib/cookies";
import { safeRedirectPath } from "@/lib/next-path";
import { redirectTo } from "@/lib/redirect";

const NEXT_MAX_AGE_SECONDS = 10 * 60;

/**
 * Same origin as the page: next.config.ts proxies /oauth2 to the backend, so this works from any machine. A safe
 * `next` path survives the round trip through GitHub in a short-lived cookie that the callback reads.
 */
export async function GET(request: NextRequest) {
  const response = redirectTo("/oauth2/authorization/github");
  const next = safeRedirectPath(request.nextUrl.searchParams.get("next"));

  if (next !== "/") {
    response.cookies.set(NEXT_COOKIE, next, {
      httpOnly: true,
      secure: process.env.NODE_ENV === "production",
      sameSite: "lax",
      path: "/",
      maxAge: NEXT_MAX_AGE_SECONDS,
    });
  }

  return response;
}
