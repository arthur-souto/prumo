import { NextResponse } from "next/server";
import { proxyFile } from "@/lib/proxy";

type Context = { params: Promise<{ id: string }> };

const ID = /^[0-9a-f-]{36}$/;

/**
 * A picture of a person or a workspace, for <img src>. It answers on the same path as the backend, so the avatarUrl the
 * backend hands out works as is. The browser sends the session cookie; the token never reaches the page.
 */
export async function GET(_request: Request, { params }: Context) {
  const { id } = await params;

  if (!ID.test(id)) {
    return new NextResponse(null, { status: 404 });
  }

  return proxyFile(`/api/v1/avatars/${id}`);
}
