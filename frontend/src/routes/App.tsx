import { WarehouseHome, TaskCenter, WarehouseRequestDetail, WarehouseWithdrawalDetail } from "@/features/v9/tasks";
import { WarehouseInventory, WarehouseBatchDetail, WarehouseQuality, WarehouseFacilities, WarehouseFacilityDetail } from "@/features/v9/inventory";
import { WarehouseAccounts, WarehouseInvoice } from "@/features/v9/accounts";
import {
  MarketHome,
  MarketsPage,
  MarketDetails,
  MarketEditor,
} from "@/features/v8/markets";
import { PriceEntry } from "@/features/v8/prices";
import { ReportHistory, ReportDetails } from "@/features/v8/history";
import {
  Representatives,
  RepresentativeDetails,
  RepresentativeWizard,
} from "@/features/v8/representatives";
import { BilingualCatalog } from "@/features/v5/market";
import { HomeV4 } from "@/features/v4/products";
import { BookingWizard, Applications } from "@/features/v10/booking";
import { MyProductsV10, ProductOverview } from "@/features/v10/products";
import { SellV4 } from "@/features/v4/selling";
import { AddV4 } from "@/features/v4/registration";
import { PricesV4 } from "@/features/v4/market";
import { ProductAssistant, ProductChat, ChatHistory } from "@/features/v12/assistant";
import { AdviceV4 } from "@/features/v4/advice";
import { AccountsV4 } from "@/features/v4/accounts";
import { NativeStartup } from "@/features/v4/startup";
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
import { useLocale } from "@/i18n/provider";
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
  const {t}=useLocale();
  return (
    <main className="standalone">
      <h1>{t(denied ? "Access restricted" : "Page not found")}</h1>
      <p>
        {t(denied
          ? "This workspace is not available for your current role."
          : "The requested page does not exist.")}
      </p>
      <Button asChild>
        <Link to="/">{t("Return to overview")}</Link>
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
      <NativeStartup />
      <BrowserRouter>
        <Suspense fallback={<Loading />}>
          <Routes>
            <Route path="/login" element={<AuthPage />} />
            <Route path="/register" element={<AuthPage register />} />
            <Route path="/pending" element={<PendingPage />} />
            <Route path="/unauthorized" element={<NotFound denied />} />
            <Route element={<Protected />}>
              <Route element={<Shell />}>
                <Route index element={operational(role) ? <WarehouseHome /> : <RoleHome />} />
                {[
                  ["warehouse/tasks", <TaskCenter />],
                  ["warehouse/requests/:id", <WarehouseRequestDetail />],
                  ["warehouse/withdrawals/:id", <WarehouseWithdrawalDetail />],
                  ["warehouse/inventory", <WarehouseInventory />],
                  ["warehouse/batches/:id", <WarehouseBatchDetail />],
                  ["warehouse/quality/:id", <WarehouseQuality />],
                  ["warehouse/facilities", <WarehouseFacilities />],
                  ["warehouse/facilities/:id", <WarehouseFacilityDetail />],
                ].map(([path, element]) => <Route key={String(path)} path={String(path)} element={<Access allow={operational(role)}>{element}</Access>}/>)}
                {[
                  ["warehouse/accounts", <WarehouseAccounts />],
                  ["warehouse/accounts/advanced", <Billing />],
                  ["warehouse/invoices/:id", <WarehouseInvoice />],
                ].map(([path, element]) => <Route key={String(path)} path={String(path)} element={<Access allow={role === "WAREHOUSE_MANAGER"}>{element}</Access>}/>)}
                <Route path="warehouse-business/advanced" element={<Access allow={role === "WAREHOUSE_MANAGER"}><WarehouseBusinessPage /></Access>}/>
                {[
                  ["my-markets", <MarketsPage />],
                  ["markets/manage", <MarketsPage />],
                  ["markets/manage/:id", <MarketDetails />],
                  ["update-prices", <PriceEntry />],
                  ["market-history", <ReportHistory />],
                  ["market-history/:id", <ReportDetails />],
                ].map(([path, element]) => (
                  <Route
                    key={String(path)}
                    path={String(path)}
                    element={
                      <Access
                        allow={
                          admin ||
                          role === "MARKET_ADMIN" ||
                          role === "MARKET_REPRESENTATIVE"
                        }
                      >
                        {element}
                      </Access>
                    }
                  />
                ))}
                {[
                  ["market-management", <MarketHome />],
                  ["markets/manage/new", <MarketEditor />],
                  ["markets/manage/:id/edit", <MarketEditor />],
                  ["market-corrections", <ReportHistory corrections />],
                  ["market-corrections/:id", <ReportDetails corrections />],
                  ["market-representatives", <Representatives />],
                  ["market-representatives/:id", <RepresentativeDetails />],
                  ["users/representatives/new", <RepresentativeWizard />],
                ].map(([path, element]) => (
                  <Route
                    key={String(path)}
                    path={String(path)}
                    element={
                      <Access allow={admin || role === "MARKET_ADMIN"}>
                        {element}
                      </Access>
                    }
                  />
                ))}
                <Route
                  path="market-catalog"
                  element={
                    admin || role === "MARKET_ADMIN" ? (
                      <BilingualCatalog />
                    ) : (
                      <Navigate to="/unauthorized" />
                    )
                  }
                />

                <Route
                  path="product/:context/:id"
                  element={<ProductOverview />}
                />
                <Route path="my-business" element={<HomeV4 />} />
                <Route path="add-products" element={<AddV4 />} />
                <Route path="storage-locations" element={<LocationsPage />} />
                <Route path="my-stock" element={<MyProductsV10 />} />
                <Route path="owned/:id" element={<OwnedProductPage />} />
                <Route
                  path="product-care/:id"
                  element={<RegisteredCarePage />}
                />
                <Route
                  path="warehouse-business"
                  element={operational(role) ? <Access allow={role === "WAREHOUSE_MANAGER"}><WarehouseHome/></Access> : <WarehouseBusinessPage />}
                />
                <Route path="storage-choice" element={<StorageChoicePage />} />
                <Route path="help" element={<HelpPage />} />
                <Route path="reports" element={<Dashboard />} />
                <Route
                  path="store"
                  element={
                    <Access allow={customer(role)}>
                      <BookingWizard />
                    </Access>
                  }
                />
                <Route
                  path="my-requests"
                  element={
                    <Access allow={customer(role)}>
                      <Applications />
                    </Access>
                  }
                />
                <Route
                  path="my-products"
                  element={
                    <Access allow={finance(role)}>
                      <MyProductsV10 />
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
                      <ProductAssistant />
                    </Access>
                  }
                />
                <Route path="advice/history" element={<Access allow={finance(role)}><ChatHistory/></Access>}/>
                <Route path="advice/chat/:id" element={<Access allow={finance(role)}><ProductChat/></Access>}/>
                <Route path="advice/tools" element={<Access allow={finance(role)}><AdviceV4/></Access>}/>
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
                    <Access allow={admin || role === "MARKET_ADMIN"}>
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
                        {kind === "warehouses" && operational(role) ? <WarehouseFacilities /> : <Catalog kind={kind} />}
                      </Access>
                    }
                  />
                ))}
                <Route
                  path="inventory"
                  element={
                    <Access allow={privateAccess}>
                      {operational(role) ? <WarehouseInventory /> : <Inventory />}
                    </Access>
                  }
                />
                <Route
                  path="requests"
                  element={
                    <Access allow={privateAccess}>
                      {operational(role) ? <TaskCenter /> : <Requests />}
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
                      {operational(role) ? <TaskCenter initial="quality" /> : <Quality />}
                    </Access>
                  }
                />
                <Route
                  path="billing"
                  element={
                    <Access allow={finance(role) || admin}>
                      {role === "WAREHOUSE_MANAGER" ? <WarehouseAccounts /> : <Billing />}
                    </Access>
                  }
                />
                <Route
                  path="withdrawals"
                  element={
                    <Access allow={privateAccess}>
                      {operational(role) ? <TaskCenter initial="release" /> : <Withdrawals />}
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
