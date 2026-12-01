import { NextResponse } from "next/server";
import { proxyFile } from "@/lib/proxy";

type Context = { params: Promise<{ id: string; evidenceId: string }> };

const SEGMENT = /^[A-Za-z0-9-]+$/;
/** The name asked for with ?download=, without extension; the extension comes from the file's type. */
const FILE_NAME = /^[A-Za-z0-9._-]{1,100}$/;

/**
 * The evidence image, for <img src>. The browser sends the session cookie; the token never reaches the page.
 * With ?download=<name> it comes as an attachment with that name, for the download button.
 */
export async function GET(request: Request, { params }: Context) {
  const { id, evidenceId } = await params;

  if (!SEGMENT.test(id) || !SEGMENT.test(evidenceId)) {
    return new NextResponse(null, { status: 404 });
  }

  const download = new URL(request.url).searchParams.get("download");
  if (download !== null && !FILE_NAME.test(download)) {
    return new NextResponse(null, { status: 400 });
  }

  return proxyFile(`/api/v1/workspaces/${id}/evidences/${evidenceId}/content`, { download: download ?? undefined });
}
