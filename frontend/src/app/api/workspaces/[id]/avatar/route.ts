import { NextResponse } from "next/server";
import { proxyToBackend, proxyUpload } from "@/lib/proxy";

type Context = { params: Promise<{ id: string }> };

const SEGMENT = /^[A-Za-z0-9-]+$/;

/** The workspace's picture. A route of its own because the upload is multipart, not JSON. */
export async function POST(request: Request, { params }: Context) {
  const { id } = await params;

  if (!SEGMENT.test(id)) {
    return NextResponse.json({ code: "notFound" }, { status: 404 });
  }

  const received = await request.formData().catch(() => null);
  const file = received?.get("file");

  if (!(file instanceof Blob)) {
    return NextResponse.json({ code: "fixFields", fields: { file: "required" } }, { status: 400 });
  }

  const form = new FormData();
  form.append("file", file, "upload");

  return proxyUpload(`/api/v1/workspaces/${id}/avatar`, form);
}

export async function DELETE(_request: Request, { params }: Context) {
  const { id } = await params;

  if (!SEGMENT.test(id)) {
    return NextResponse.json({ code: "notFound" }, { status: 404 });
  }

  return proxyToBackend(`/api/v1/workspaces/${id}/avatar`, "DELETE");
}
