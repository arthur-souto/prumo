import { proxyToBackend } from "@/lib/proxy";

type Context = { params: Promise<{ id: string }> };

export async function DELETE(_request: Request, { params }: Context) {
  const { id } = await params;

  return proxyToBackend(`/api/v1/users/me/tokens/${encodeURIComponent(id)}`, "DELETE");
}
