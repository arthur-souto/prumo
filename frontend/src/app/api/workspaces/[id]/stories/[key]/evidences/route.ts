import { NextResponse } from "next/server";
import { proxyToBackend, proxyUpload } from "@/lib/proxy";

type Context = { params: Promise<{ id: string; key: string }> };

const SEGMENT = /^[A-Za-z0-9._-]+$/;

/** Lists the story's evidences. A route of its own because the upload below is multipart, not JSON. */
export async function GET(_request: Request, { params }: Context) {
  const { id, key } = await params;

  if (!SEGMENT.test(id) || !SEGMENT.test(key)) {
    return NextResponse.json({ code: "notFound" }, { status: 404 });
  }

  return proxyToBackend(`/api/v1/workspaces/${id}/stories/${key}/evidences`, "GET");
}

/** Forwards only the "file" part. Its type and size are checked by the backend, by the file's content. */
export async function POST(request: Request, { params }: Context) {
  const { id, key } = await params;

  if (!SEGMENT.test(id) || !SEGMENT.test(key)) {
    return NextResponse.json({ code: "notFound" }, { status: 404 });
  }

  const received = await request.formData().catch(() => null);
  const file = received?.get("file");

  if (!(file instanceof Blob)) {
    return NextResponse.json({ code: "fixFields", fields: { file: "required" } }, { status: 400 });
  }

  const form = new FormData();
  form.append("file", file, "upload");

  return proxyUpload(`/api/v1/workspaces/${id}/stories/${key}/evidences`, form);
}
