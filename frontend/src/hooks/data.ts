import { useQuery } from "@tanstack/react-query";
import { api } from "@/api/client";
import type { Entity } from "@/types/api";
export function useApi<T = Entity>(path: string, enabled = true) {
  return useQuery({
    queryKey: ["api", path],
    queryFn: ({ signal }) => api<T>(path, { signal }),
    enabled: enabled && !!path,
    retry: false,
    staleTime: 30000,
  });
}
