import {
  createContext,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import { useQueryClient } from "@tanstack/react-query";
import { api, resetCsrf, ApiError } from "@/api/client";
import type { User } from "@/types/api";
const Context = createContext<{
  user: User | null;
  loading: boolean;
  error: unknown;
  restore: () => Promise<void>;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}>({
  user: null,
  loading: true,
  error: null,
  restore: async () => {},
  login: async () => {},
  logout: async () => {},
});
export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>();
  const client = useQueryClient();
  async function restore() {
    setLoading(true);
    setError(undefined);
    try {
      setUser(await api<User>("/auth/me"));
    } catch (e) {
      setUser(null);
      if (!(e instanceof ApiError && e.status === 401)) setError(e);
    } finally {
      setLoading(false);
    }
  }
  useEffect(() => {
    void restore();
    const expired = () => {
      setUser(null);
      client.clear();
    };
    window.addEventListener("stockpilot:expired", expired);
    return () => window.removeEventListener("stockpilot:expired", expired);
  }, []);
  async function login(email: string, password: string) {
    const u = await api<User>("/auth/login", {
      method: "POST",
      body: { email, password },
    });
    resetCsrf();
    client.clear();
    setUser(u);
  }
  async function logout() {
    await api("/auth/logout", { method: "POST" });
    resetCsrf();
    client.clear();
    setUser(null);
  }
  return (
    <Context.Provider value={{ user, loading, error, restore, login, logout }}>
      {children}
    </Context.Provider>
  );
}
export const useSession = () => useContext(Context);
export const customer = (role: string) =>
  role === "FARMER" || role === "TRADER";
export const operational = (role: string) =>
  role === "WAREHOUSE_MANAGER" || role === "WAREHOUSE_STAFF";
export const finance = (role: string) =>
  customer(role) || role === "WAREHOUSE_MANAGER";
