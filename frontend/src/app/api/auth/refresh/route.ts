import type { NextRequest } from "next/server";
import { clearSession, readRefreshToken, writeSession } from "@/lib/cookies";
import { redirectTo } from "@/lib/redirect";
import { refreshTokens } from "@/lib/refresh";
import { safeRedirectPath, withNext } from "@/lib/next-path";

export async function GET(request: NextRequest) {
  const refreshToken = await readRefreshToken();
  const path = safeRedirectPath(request.nextUrl.searchParams.get("next"));

  if (request.nextUrl.searchParams.has("clear") || !refreshToken) {
    return clearSession(redirectTo(withNext("/login", path)));
  }

  const result = await refreshTokens(refreshToken);

  if (result.kind !== "renewed") {
    return clearSession(redirectTo(withNext("/login", path)));
  }

  const next = new URL(path, "http://placeholder");
  next.searchParams.set("refreshed", "1");

  return writeSession(redirectTo(`${next.pathname}${next.search}${next.hash}`), result.tokens);
}
