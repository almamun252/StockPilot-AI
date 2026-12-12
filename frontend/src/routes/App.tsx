import {ProductsV4,HomeV4,ProductDetailV4} from "@/features/v4/products";
import {SellV4} from "@/features/v4/selling";
import {AddV4} from "@/features/v4/registration";
import {PricesV4} from "@/features/v4/market";
import {AdviceV4} from "@/features/v4/advice";
import {AccountsV4} from "@/features/v4/accounts";
import {NativeStartup} from "@/features/v4/startup";
import "@/features/v4/v4.css";
import { AddProductPage, LocationsPage } from "@/features/owned/registration";
import {
  OwnedProductsPage,
  OwnedProductPage,
  RegisteredCarePage,
} from "@/features/owned/products";
import {
  WarehouseBusinessPage,
  StorageChoicePage,
} from "@/features/owned/business";
import { RoleHome, HelpPage } from "@/features/workspace/home";
import { StoreWizard, RequestTracking } from "@/features/workspace/storage";
import {
  MyProducts,
  MarketPrices,
  SmartAdvice,
  SellJourney,
  MoneyHub,
} from "@/features/workspace/customer";
import { lazy, Suspense, Component, type ReactNode } from "react";
import {
  BrowserRouter,
  Routes,
  Route,
  Navigate,
  Link,
  Outlet,
} from "react-router-dom";
import {
  useSession,
  customer,
  operational,
  finance,
} from "@/features/auth/session";
import { Shell } from "@/layouts/Shell";
import { Loading, ErrorPanel } from "@/components/common";
import { Button } from "@/components/ui/button";
import { AuthPage, PendingPage, ProfilePage } from "@/features/auth/pages";
const AISettings = lazy(() =>
  import("@/features/settings/AISettingsPage").then((m) => ({
    default: m.AISettingsPage,
  })),
);
const Dashboard = lazy(() =>
  import("@/features/dashboard/page").then((m) => ({
    default: m.DashboardPage,
  })),
);
const Catalog = lazy(() =>
  import("@/features/catalog/pages").then((m) => ({ default: m.CatalogPage })),
);
const Users = lazy(() =>
  import("@/features/catalog/pages").then((m) => ({ default: m.UsersPage })),
);
const Inventory = lazy(() =>
  import("@/features/inventory/pages").then((m) => ({
    default: m.InventoryPage,
  })),
);
const Requests = lazy(() =>
  import("@/features/inventory/pages").then((m) => ({
    default: m.RequestsPage,
  })),
);
const Quality = lazy(() =>
  import("@/features/inventory/pages").then((m) => ({
    default: m.QualityPage,
  })),
);
const Movements = lazy(() =>
  import("@/features/inventory/pages").then((m) => ({
    default: m.MovementsPage,
  })),
);
const Billing = lazy(() =>
  import("@/features/billing/pages").then((m) => ({ default: m.BillingPage })),
);
const Withdrawals = lazy(() =>
  import("@/features/withdrawals/pages").then((m) => ({
    default: m.WithdrawalsPage,
  })),
);
const Releases = lazy(() =>
  import("@/features/withdrawals/pages").then((m) => ({
    default: m.ReleasesPage,
  })),
);
const Sales = lazy(() =>
  import("@/features/withdrawals/pages").then((m) => ({
    default: m.SalesPage,
  })),
);
const Market = lazy(() =>
  import("@/features/market/pages").then((m) => ({ default: m.MarketPage })),
);
const Forecasting = lazy(() =>
  import("@/features/market/pages").then((m) => ({
    default: m.ForecastingPage,
  })),
);
const Advisor = lazy(() =>
  import("@/features/advisor/page").then((m) => ({ default: m.AdvisorPage })),
);
const Notifications = lazy(() =>
  import("@/features/notifications/page").then((m) => ({
    default: m.NotificationsPage,
  })),
);
function Protected() {
  const s = useSession();
  if (s.loading)
    return (
      <main className="standalone">
        <Loading />
      </main>
    );
  if (s.error)
    return (
      <main className="standalone">
        <ErrorPanel error={s.error} retry={() => void s.restore()} />
      </main>
    );
  if (!s.user) return <Navigate to="/login" replace />;
  if (s.user.status === "PENDING") return <Navigate to="/pending" replace />;
  return <Outlet />;
}
function Access({ allow, children }: { allow: boolean; children: ReactNode }) {
  return allow ? <>{children}</> : <Navigate to="/unauthorized" replace />;
}
function NotFound({ denied = false }: { denied?: boolean }) {
  return (
    <main className="standalone">
      <h1>{denied ? "Access restricted" : "Page not found"}</h1>
      <p>
        {denied
          ? "This workspace is not available for your current role."
          : "The requested page does not exist."}
      </p>
      <Button asChild>
        <Link to="/">Return to overview</Link>
      </Button>
    </main>
  );
}
class Boundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() {
    return { failed: true };
  }
  render() {
    return this.state.failed ? (
      <main className="standalone">
        <h1>Workspace could not render</h1>
        <p>
          Reload the application to restore your session. If a previous
          submission had an unknown outcome, inspect its record before
          submitting again.
        </p>
        <Button onClick={() => location.reload()}>Reload application</Button>
      </main>
    ) : (
      this.props.children
    );
  }
}
export function App() {
  const { user } = useSession();
  const role = user?.role || "";
  const admin = role === "SYSTEM_ADMIN",
    privateAccess = customer(role) || operational(role);
  return (
    <Boundary>
      <NativeStartup/>
      <BrowserRouter>
        <Suspense fallback={<Loading />}>
          <Routes>
            <Route path="/login" element={<AuthPage />} />
            <Route path="/register" element={<AuthPage register />} />
            <Route path="/pending" element={<PendingPage />} />
            <Route path="/unauthorized" element={<NotFound denied />} />
            <Route element={<Protected />}>
              <Route element={<Shell />}>
                <Route index element={<RoleHome />} />
                <Route path="product/:context/:id" element={<ProductDetailV4/>}/>
                <Route path="my-business" element={<HomeV4/>}/>
                <Route path="add-products" element={<AddV4 />} />
                <Route path="storage-locations" element={<LocationsPage />} />
                <Route path="my-stock" element={<ProductsV4 />} />
                <Route path="owned/:id" element={<OwnedProductPage />} />
                <Route
                  path="product-care/:id"
                  element={<RegisteredCarePage />}
                />
                <Route
                  path="warehouse-business"
                  element={<WarehouseBusinessPage />}
                />
                <Route path="storage-choice" element={<StorageChoicePage />} />
                <Route path="help" element={<HelpPage />} />
                <Route path="reports" element={<Dashboard />} />
                <Route
                  path="store"
                  element={
                    <Access allow={customer(role)}>
                      <StoreWizard />
                    </Access>
                  }
                />
                <Route
                  path="my-requests"
                  element={
                    <Access allow={customer(role)}>
                      <RequestTracking />
                    </Access>
                  }
                />
                <Route
                  path="my-products"
                  element={
                    <Access allow={finance(role)}>
                      <ProductsV4 />
                    </Access>
                  }
                />
                <Route
                  path="sell"
                  element={
                    <Access allow={finance(role)}>
                      <SellV4 />
                    </Access>
                  }
                />
                <Route
                  path="bills"
                  element={
                    <Access allow={finance(role)}>
                      <AccountsV4 />
                    </Access>
                  }
                />
                <Route path="prices" element={<PricesV4 />} />
                <Route
                  path="advice"
                  element={
                    <Access allow={finance(role)}>
                      <AdviceV4 />
                    </Access>
                  }
                />
                <Route path="profile" element={<ProfilePage />} />
                <Route
                  path="settings/ai"
                  element={
                    <Access allow={finance(role) || admin}>
                      <AISettings />
                    </Access>
                  }
                />
                <Route
                  path="users"
                  element={
                    <Access allow={admin}>
                      <Users />
                    </Access>
                  }
                />
                {(
                  ["products", "categories", "warehouses", "units"] as const
                ).map((kind) => (
                  <Route
                    key={kind}
                    path={kind}
                    element={
                      <Access allow={kind !== "categories" || admin}>
                        <Catalog kind={kind} />
                      </Access>
                    }
                  />
                ))}
                <Route
                  path="inventory"
                  element={
                    <Access allow={privateAccess}>
                      <Inventory />
                    </Access>
                  }
                />
                <Route
                  path="requests"
                  element={
                    <Access allow={privateAccess}>
                      <Requests />
                    </Access>
                  }
                />
                <Route
                  path="movements"
                  element={
                    <Access allow={privateAccess}>
                      <Movements />
                    </Access>
                  }
                />
                <Route
                  path="quality"
                  element={
                    <Access allow={privateAccess}>
                      <Quality />
                    </Access>
                  }
                />
                <Route
                  path="billing"
                  element={
                    <Access allow={finance(role) || admin}>
                      <Billing />
                    </Access>
                  }
                />
                <Route
                  path="withdrawals"
                  element={
                    <Access allow={privateAccess}>
                      <Withdrawals />
                    </Access>
                  }
                />
                <Route
                  path="releases"
                  element={
                    <Access allow={privateAccess}>
                      <Releases />
                    </Access>
                  }
                />
                <Route
                  path="sales"
                  element={
                    <Access allow={finance(role)}>
                      <Sales />
                    </Access>
                  }
                />
                <Route path="market" element={<Market />} />
                <Route path="forecasting" element={<Forecasting />} />
                <Route
                  path="advisor"
                  element={
                    <Access allow={finance(role)}>
                      <Advisor />
                    </Access>
                  }
                />
                <Route
                  path="notifications"
                  element={
                    <Access allow={privateAccess}>
                      <Notifications />
                    </Access>
                  }
                />
              </Route>
            </Route>
            <Route path="*" element={<NotFound />} />
          </Routes>
        </Suspense>
      </BrowserRouter>
    </Boundary>
  );
}
