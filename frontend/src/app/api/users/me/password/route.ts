import { NextResponse } from "next/server";
import { clearSession } from "@/lib/cookies";
import { proxyToBackend } from "@/lib/proxy";

/** Changes the password. The backend ends every session, so this one's cookies are cleared too and the person signs in again. */
export async function PUT(request: Request) {
  const body = await request.json().catch(() => null);

  if (typeof body?.currentPassword !== "string" || typeof body?.newPassword !== "string") {
    return NextResponse.json({ code: "fixFields", fields: {} }, { status: 400 });
  }

  const response = await proxyToBackend("/api/v1/users/me/password", "PUT", {
    currentPassword: body.currentPassword,
    newPassword: body.newPassword,
  });

  return response.status === 204 ? clearSession(response) : response;
}
