import { NextResponse } from "next/server";
import { proxyToBackend, proxyUpload } from "@/lib/proxy";

/** Forwards only the "file" part. Its type and size are checked by the backend, by the file's content. */
export async function POST(request: Request) {
  const received = await request.formData().catch(() => null);
  const file = received?.get("file");

  if (!(file instanceof Blob)) {
    return NextResponse.json({ code: "fixFields", fields: { file: "required" } }, { status: 400 });
  }

  const form = new FormData();
  form.append("file", file, "upload");

  return proxyUpload("/api/v1/users/me/avatar", form);
}

export async function DELETE() {
  return proxyToBackend("/api/v1/users/me/avatar", "DELETE");
}
