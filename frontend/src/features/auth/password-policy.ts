import { useApi } from "@/hooks/data";
export function usePasswordPolicy(enabled = true) {
  return useApi<{ minimumLength: number; maximumLength: number }>(
    "/auth/password-policy",
    enabled,
  );
}
