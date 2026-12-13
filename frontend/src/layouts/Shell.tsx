import { MobileTools } from "@/features/mobile/MobileTools";
import { useOwnedWorkspace } from "@/features/owned/shared";
import { DemoIndicator } from "@/features/demo/demo";
import { useState, useEffect } from "react";
import {
  NavLink,
  Outlet,
  Link,
  useLocation,
  useNavigate,
} from "react-router-dom";
import {
  Sprout,
  LayoutDashboard,
  Warehouse,
  Boxes,
  Users,
  Package,
  ClipboardList,
  Receipt,
  ArrowUpFromLine,
  ShoppingBasket,
  Activity,
  ChartNoAxesCombined,
  Sparkles,
  Bell,
  PanelLeftClose,
  Menu,
  Moon,
  Sun,
  LogOut,
  ChevronRight,
  UserRound,
  ArrowLeftRight,
  Layers,
} from "lucide-react";
import {
  useSession,
  customer,
  operational,
  finance,
} from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import { useApi } from "@/hooks/data";
import { Button } from "@/components/ui/button";
import { ErrorPanel } from "@/components/common";
import type { Entity } from "@/types/api";
export function Shell() {
  const { user, logout } = useSession();
  const { language, setLanguage, t } = useLocale();
  const [mobile, setMobile] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [dark, setDark] = useState(
    () => localStorage.getItem("stockpilot.theme.v2") === "dark",
  );
  const [error, setError] = useState<unknown>();
  const path = useLocation();
  const navigate = useNavigate();
  useEffect(() => {
    const close = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMobile(false);
    };
    document.addEventListener("keydown", close);
    return () => document.removeEventListener("keydown", close);
  }, []);
  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem("stockpilot.theme.v2", dark ? "dark" : "light");
  }, [dark]);
  useEffect(() => {
    setMobile(false);
  }, [path.pathname]);
  const workspace = useOwnedWorkspace();
  const role = user!.role;
  const admin = role === "SYSTEM_ADMIN";
  const marketAdmin = role === "MARKET_ADMIN";
  const representative = role === "MARKET_REPRESENTATIVE" || marketAdmin;
  const op = operational(role);
  const own = customer(role);
  const count = useApi<Entity>(
    "/notifications/unread-count",
    !admin && !representative,
  );
  const [notices, setNotices] = useState(false);
  const preview = useApi<Entity>(
    "/notifications?size=5&page=0&unread=true",
    notices && !admin && !representative,
  );
  const nav = (
    representative
      ? [
          ["/", "Home", LayoutDashboard, true],
          [
            marketAdmin ? "/markets/manage" : "/my-markets",
            marketAdmin ? "Manage Markets" : "My Markets",
            Warehouse,
            true,
          ],
          ["/update-prices", "Update Prices", ChartNoAxesCombined, true],
          ["/market-history", "Update History", ClipboardList, true],
        ]
      : admin
        ? [
            ["/", "System Overview", LayoutDashboard, true],
            ["/users", "People & Approvals", Users, true],
            ["/warehouses", "Warehouse Setup", Warehouse, true],
            ["/products", "Product Catalog", Package, true],
            [
              "/market-management",
              "Market Management",
              ChartNoAxesCombined,
              true,
            ],
            ["/billing", "Financial Reports", Receipt, true],
          ]
        : own
          ? [
              ["/", "Home", LayoutDashboard, true],
              ["/my-products", "My Products", Boxes, true],
              ["/prices", "Market Prices", ChartNoAxesCombined, true],
              ["/bills", "My Accounts", Receipt, true],
            ]
          : [
              ["/", "Home", LayoutDashboard, true],
              ["/warehouse/tasks", "Tasks", ClipboardList, true],
              ["/warehouse/inventory", "Warehouse Inventory", Boxes, true],
              ["/warehouse/facilities", "Warehouses", Warehouse, true],
              ["/warehouse/accounts", "Accounts", Receipt, role === "WAREHOUSE_MANAGER"],
            ]
  ) as readonly (readonly [string, string, typeof Boxes, boolean])[];
  const secondary = [
    [
      "/add-products",
      "Add Products",
      Package,
      own || !!workspace.data?.warehouses.length,
    ],
    [
      "/storage-locations",
      "My Storage Locations",
      Warehouse,
      own || !!workspace.data?.warehouses.length,
    ],
    [
      "/my-business",
      "My Product Business",
      Package,
      !!workspace.data?.warehouses.length,
    ],
    [
      "/warehouse-business",
      "Warehouse Business",
      Warehouse,
      admin,
    ],
    ["/my-requests", "My Storage Applications", ClipboardList, own],
    ["/store", "Book Warehouse Storage", Warehouse, own],
    ["/releases", "Released Products & Sales", ShoppingBasket, own],
    ["/movements", "Product History", ArrowLeftRight, own],
    ["/warehouse/inventory", "Warehouse Inventory", Boxes, op],
    ["/movements", "Operation History", Activity, op],
    ["/releases", "Release history", ArrowUpFromLine, op],
    ["/reports", "Detailed Reports", Activity, admin || role === "WAREHOUSE_MANAGER"],
    ["/categories", "Product Categories", Layers, admin],
    ["/units", "Storage Units", Layers, admin],
    [
      "/forecasting",
      "Advanced Analysis",
      ChartNoAxesCombined,
      admin || op || marketAdmin,
    ],
    ["/notifications", "Notifications", Bell, !admin && !representative],
    ["/market-representatives", "Manage Representatives", Users, marketAdmin],
    ["/market-corrections", "Review Corrections", ClipboardList, marketAdmin],
    ["/market-catalog", "Catalog settings", Boxes, marketAdmin || admin],
    ["/settings/ai", "AI Settings", Sparkles, finance(role) || admin],
    ["/profile", "Profile", UserRound, true],
    ["/help", "How to use StockPilot", Activity, true],
  ] as const;
  return (
    <div className={`app-shell ${collapsed ? "collapsed" : ""}`}>
      <a href="#main" className="skip-link">
        Skip to main content
      </a>
      {mobile && (
        <button
          className="sidebar-backdrop"
          aria-label="Close navigation"
          onClick={() => setMobile(false)}
        />
      )}
      <aside className={`sidebar ${mobile ? "mobile-open" : ""}`}>
        <Link to="/" className="brand">
          <span className="brand-mark">
            <Sprout size={22} />
          </span>
          <span className="brand-word">
            StockPilot <small>AI</small>
          </span>
        </Link>
        <div className="workspace-chip">
          <span className="workspace-avatar">
            {admin ? "A" : representative ? "M" : op ? "W" : "P"}
          </span>
          <span className="nav-label">
            {admin
              ? "Administration"
              : representative
                ? t(
                    marketAdmin
                      ? "Market Administrator"
                      : "Market Representative",
                  )
                : op
                  ? "Warehouse operations"
                  : "Product owner"}
            <small>{t(role)}</small>
          </span>
        </div>
        <span className="nav-section nav-label">WORKSPACE</span>
        <nav>
          {nav
            .filter((n) => n[3])
            .map(([to, title, Icon]) => (
              <NavLink
                key={to}
                end={to === "/"}
                to={to}
                title={t(title)}
                className={({ isActive }) =>
                  isActive &&
                  (!to.includes("?") ||
                    path.search === to.slice(to.indexOf("?")))
                    ? "active"
                    : ""
                }
              >
                <Icon size={18} />
                <span className="nav-label">{t(title)}</span>
                {title === "Smart Advice" && (
                  <small className="nav-label nav-tag">{t("Advice")}</small>
                )}
              </NavLink>
            ))}
        </nav>
        <details className="secondary-nav">
          <summary>{t("More & Settings")}</summary>
          <nav>
            {secondary
              .filter((n) => n[3])
              .map(([to, title, Icon]) => (
                <NavLink key={to} to={to}>
                  <Icon size={17} />
                  <span className="nav-label">{t(title)}</span>
                </NavLink>
              ))}
          </nav>
        </details>
        <section className="v7-settings-panel">
          <h3>{t("Settings")}</h3>
          <button
            className="v7-language"
            onClick={() => setLanguage(language === "en" ? "bn" : "en")}
          >
            {t("Language")}: {language === "en" ? "বাংলা" : "English"}
          </button>
          <button onClick={() => setDark(!dark)}>
            {dark ? <Sun size={18} /> : <Moon size={18} />}{" "}
            {t(dark ? "Light theme" : "Dark theme")}
          </button>
          <Link to="/profile">{t("Account settings")}</Link>
          {(finance(role) || admin) && (
            <Link to="/settings/ai">{t("AI configuration")}</Link>
          )}
          <details>
            <summary>{t("Demo information")}</summary>
            <DemoIndicator />
            <p>
              {t(
                "University showcase: some prices are illustrative. Check observation details before trading.",
              )}
            </p>
          </details>
        </section>
        <div className="sidebar-bottom">
          <div className="system-state">
            <span />
            Authorized workspace
          </div>
          <p className="nav-label">BDT · kilograms · Asia/Dhaka</p>
          <button
            onClick={() => setCollapsed(!collapsed)}
            className="collapse-button"
            aria-label="Collapse navigation"
          >
            <PanelLeftClose size={17} />
            <span className="nav-label">Collapse sidebar</span>
          </button>
        </div>
      </aside>
      <div className="workspace">
        <header className="topbar">
          <div className="v7-mobile-brand">
            {(/^\/(product|owned|product-care)\//.test(path.pathname) ||
              path.pathname === "/add-products" ||
              path.pathname === "/sell") && (
              <button
                className="icon-button"
                aria-label={t("Back")}
                onClick={() =>
                  navigate(
                    path.pathname === "/add-products" ? "/" : "/my-products",
                  )
                }
              >
                ←
              </button>
            )}
            <strong>StockPilot AI</strong>
          </div>
          <button
            className="icon-button mobile-toggle"
            onClick={() => setMobile(!mobile)}
            aria-label="Open navigation"
          >
            <Menu />
          </button>
          <div className="breadcrumbs">
            <span>Workspace</span>
            <ChevronRight size={13} />
            <strong>
              {t(
                nav.find((n) => n[0].split("?")[0] === path.pathname)?.[1] ||
                  secondary.find(
                    (n) => n[0].split("?")[0] === path.pathname,
                  )?.[1] ||
                  (path.pathname.startsWith("/owned/")
                    ? "My Products"
                    : path.pathname.startsWith("/product-care/")
                      ? "Product Care Assistant"
                      : "Workspace"),
              )}
            </strong>
          </div>
          <div className="header-actions">
            <DemoIndicator />
            <button
              className="language-chip"
              onClick={() => setLanguage(language === "en" ? "bn" : "en")}
            >
              {language === "en" ? "বাংলা" : "EN"}
            </button>
            <button
              className="icon-button"
              aria-label="Toggle color theme"
              onClick={() => setDark(!dark)}
            >
              {dark ? <Sun size={18} /> : <Moon size={18} />}
            </button>
            {!admin && !representative && (
              <div className="dropdown-wrap">
                <button
                  className="icon-button"
                  aria-label={t("Notifications")}
                  aria-expanded={notices}
                  onClick={() => setNotices(!notices)}
                >
                  <Bell size={19} />
                  {Number(count.data?.unreadCount) > 0 && (
                    <span className="notification-dot" />
                  )}
                </button>
                {notices && (
                  <div className="notification-dropdown">
                    <h3>{t("Notifications")}</h3>
                    <ErrorPanel error={preview.error} />
                    {Array.isArray(preview.data?.items) &&
                      (preview.data.items as Entity[]).map((n) => (
                        <p key={String(n.id)}>{String(n.message)}</p>
                      ))}
                    <Link to="/notifications" onClick={() => setNotices(false)}>
                      View all notifications →
                    </Link>
                  </div>
                )}
              </div>
            )}
            <details className="profile-menu">
              <summary aria-label={t("Profile")}>
                <span className="avatar">{user!.displayName.slice(0, 1)}</span>
                <span>
                  {user!.displayName}
                  <small>{t(role)}</small>
                </span>
              </summary>
              <div>
                <Link to="/profile">
                  <UserRound size={15} />
                  {t("Profile")}
                </Link>
                <button
                  onClick={() => {
                    void logout().catch(setError);
                  }}
                >
                  <LogOut size={15} />
                  {t("Sign out")}
                </button>
              </div>
            </details>
          </div>
        </header>
        <main id="main" className="main-content" tabIndex={-1}>
          <ErrorPanel error={error} />
          <Outlet />
        </main>
        {!path.pathname.startsWith("/advice/chat/") && <MobileTools onMenu={() => setMobile(true)} />}
        <footer className="app-footer">
          StockPilot AI <span>{t("Storage, markets and your next step.")}</span>
          <span>Business dates: Asia/Dhaka</span>
        </footer>
      </div>
    </div>
  );
}
