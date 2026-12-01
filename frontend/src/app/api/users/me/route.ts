import { NextResponse } from "next/server";
import { proxyToBackend } from "@/lib/proxy";

/** Changes the name. Only the name is forwarded; the e-mail cannot be changed. */
export async function PUT(request: Request) {
  const body = await request.json().catch(() => null);

  if (typeof body?.name !== "string") {
    return NextResponse.json({ code: "fixFields", fields: { name: "required" } }, { status: 400 });
  }

  return proxyToBackend("/api/v1/users/me", "PUT", { name: body.name });
}
