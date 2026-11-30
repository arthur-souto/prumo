import { NextResponse } from "next/server";
import { proxyFile } from "@/lib/proxy";

type Context = { params: Promise<{ id: string; evidenceId: string }> };

const SEGMENT = /^[A-Za-z0-9-]+$/;

/** The evidence image, for <img src>. The browser sends the session cookie; the token never reaches the page. */
export async function GET(_request: Request, { params }: Context) {
  const { id, evidenceId } = await params;

  if (!SEGMENT.test(id) || !SEGMENT.test(evidenceId)) {
    return new NextResponse(null, { status: 404 });
  }

  return proxyFile(`/api/v1/workspaces/${id}/evidences/${evidenceId}/content`);
}
