"use client";

import { Plus } from "lucide-react";
import { useRouter, useSearchParams } from "next/navigation";
import { createContext, useContext, useEffect, useState, type ReactNode } from "react";
import { Button } from "@/components/ui/Button";
import { useT } from "@/i18n/client";
import { CreateWorkspaceModal } from "../CreateWorkspaceModal";

const CreateWorkspaceContext = createContext<() => void>(() => undefined);

export const useCreateWorkspace = () => useContext(CreateWorkspaceContext);

export function CreateWorkspaceProvider({ children }: { children: ReactNode }) {
  const router = useRouter();
  const params = useSearchParams();
  const requested = params.get("create") === "1";
  const [creating, setCreating] = useState(requested);
  const [seenRequest, setSeenRequest] = useState(requested);

  if (seenRequest !== requested) {
    setSeenRequest(requested);
    if (requested) setCreating(true);
  }

  useEffect(() => {
    if (requested) router.replace("/");
  }, [requested, router]);

  return (
    <CreateWorkspaceContext.Provider value={() => setCreating(true)}>
      {children}
      <CreateWorkspaceModal open={creating} onClose={() => setCreating(false)} />
    </CreateWorkspaceContext.Provider>
  );
}

export function CreateWorkspaceButton() {
  const t = useT();
  const create = useCreateWorkspace();

  return (
    <Button appearance="primary" icon={<Plus size={16} aria-hidden="true" />} onClick={create}>
      {t("workspaces.create")}
    </Button>
  );
}
