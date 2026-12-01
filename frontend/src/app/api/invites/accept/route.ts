import { NextResponse } from "next/server";
import { proxyToBackend } from "@/lib/proxy";

export async function POST(request: Request) {
  const body = await request.json().catch(() => null);

  if (typeof body?.token !== "string" || body.token.length === 0) {
    return NextResponse.json({ code: "notFound" }, { status: 404 });
  }

  return proxyToBackend("/api/v1/invites/accept", "POST", { token: body.token });
}
