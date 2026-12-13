import ReactDOM from "react-dom/client";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { SessionProvider } from "@/features/auth/session";
import { LocaleProvider } from "@/i18n/provider";
import { App } from "@/routes/App";
import "@/styles/app.css";
import "@/features/v7/v7.css";
import "@/features/v8/market.css";
import "@/features/v9/warehouse.css";
import "@/features/v10/booking.css";
import "@/styles/validation.css";
import "@/features/v12/chat.css";
const client = new QueryClient({
  defaultOptions: {
    queries: { retry: false, refetchOnWindowFocus: false },
    mutations: { retry: false },
  },
});
ReactDOM.createRoot(document.getElementById("root")!).render(
  <QueryClientProvider client={client}>
    <LocaleProvider>
      <SessionProvider>
        <App />
      </SessionProvider>
    </LocaleProvider>
  </QueryClientProvider>,
);
