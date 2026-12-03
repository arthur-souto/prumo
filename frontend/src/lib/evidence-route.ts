import { NextResponse } from "next/server";
import { proxyToBackend, proxyUpload } from "./proxy";

type Context = { params: Promise<{ id: string; key: string }> };

const SEGMENT = /^[A-Za-z0-9._-]+$/;

/** Lists and attaches the evidences of a story or a subtask. Their own routes because the upload is multipart, not JSON. */
export function evidenceRoutes(owner: "stories" | "subtasks") {
  async function path({ params }: Context) {
    const { id, key } = await params;

    return SEGMENT.test(id) && SEGMENT.test(key) ? `/api/v1/workspaces/${id}/${owner}/${key}/evidences` : null;
  }

  const notFound = () => NextResponse.json({ code: "notFound" }, { status: 404 });

  return {
    async GET(_request: Request, context: Context) {
      const target = await path(context);

      return target ? proxyToBackend(target, "GET") : notFound();
    },

    /** Forwards only the "file" part. Its type and size are checked by the backend, by the file's content. */
    async POST(request: Request, context: Context) {
      const target = await path(context);

      if (!target) return notFound();

      const received = await request.formData().catch(() => null);
      const file = received?.get("file");

      if (!(file instanceof Blob)) {
        return NextResponse.json({ code: "fixFields", fields: { file: "required" } }, { status: 400 });
      }

      const form = new FormData();
      form.append("file", file, "upload");

      return proxyUpload(target, form);
    },
  };
}
