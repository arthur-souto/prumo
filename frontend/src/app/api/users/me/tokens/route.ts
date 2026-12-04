import { NextResponse } from "next/server";
import { proxyToBackend } from "@/lib/proxy";

export async function GET() {
  return proxyToBackend("/api/v1/users/me/tokens", "GET");
}

/** Creates a token. Only name, scope and expiresInDays are forwarded. */
export async function POST(request: Request) {
  const body = await request.json().catch(() => null);

  if (typeof body?.name !== "string" || (body.scope !== "READ" && body.scope !== "WRITE")) {
    return NextResponse.json({ code: "fixFields", fields: { name: "required" } }, { status: 400 });
  }

  const expiresInDays = typeof body.expiresInDays === "number" ? body.expiresInDays : null;

  return proxyToBackend("/api/v1/users/me/tokens", "POST", { name: body.name, scope: body.scope, expiresInDays });
}
