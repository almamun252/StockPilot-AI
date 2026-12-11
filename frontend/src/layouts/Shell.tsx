import { useState, useEffect } from "react";
import { NavLink, Outlet, Link, useLocation } from "react-router-dom";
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
    () =>
      localStorage.getItem("stockpilot.theme") === "dark" ||
      (!localStorage.getItem("stockpilot.theme") &&
        matchMedia("(prefers-color-scheme: dark)").matches),
  );
  const [error, setError] = useState<unknown>();
  const path = useLocation();
  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem("stockpilot.theme", dark ? "dark" : "light");
  }, [dark]);
  useEffect(() => {
    setMobile(false);
  }, [path.pathname]);
  const role = user!.role;
  const admin = role === "SYSTEM_ADMIN";
  const op = operational(role);
  const own = customer(role);
  const count = useApi<Entity>("/notifications/unread-count", !admin);
  const [notices, setNotices] = useState(false);
  const preview = useApi<Entity>(
    "/notifications?size=5&page=0&unread=true",
    notices && !admin,
  );
  const nav = [
    ["/settings/ai", "AI Configuration", Sparkles, finance(role) || admin],
    ["/", "Overview", LayoutDashboard, true],
    ["/inventory", "Inventory", Boxes, !admin],
    ["/requests", "Requests", ClipboardList, !admin],
    ["/warehouses", "Warehouses", Warehouse, true],
    ["/units", "Storage units", Layers, true],
    ["/products", "Products", Package, true],
    ["/categories", "Categories", Layers, admin],
    ["/users", "Users", Users, admin],
    ["/quality", "Quality", Activity, !admin],
    ["/billing", "Billing", Receipt, finance(role) || admin],
    ["/withdrawals", "Withdrawals", ArrowUpFromLine, !admin],
    ["/releases", "Releases", ArrowLeftRight, !admin],
    ["/sales", "Sales", ShoppingBasket, finance(role)],
    ["/movements", "Movements", ArrowLeftRight, !admin],
    ["/market", "Market", ChartNoAxesCombined, true],
    ["/forecasting", "Forecasting", Activity, true],
    ["/advisor", "AI Advisor", Sparkles, finance(role)],
    ["/notifications", "Notifications", Bell, !admin],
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
            {admin ? "A" : op ? "W" : "P"}
          </span>
          <span className="nav-label">
            {admin
              ? "Administration"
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
              <NavLink key={to} end={to === "/"} to={to} title={t(title)}>
                <Icon size={18} />
                <span className="nav-label">{t(title)}</span>
                {title === "AI Advisor" && (
                  <small className="nav-label nav-tag">ADVISORY</small>
                )}
              </NavLink>
            ))}
        </nav>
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
              {t(nav.find((n) => n[0] === path.pathname)?.[1] || "Profile")}
            </strong>
          </div>
          <div className="header-actions">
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
            {!admin && (
              <div className="dropdown-wrap">
                <button
                  className="icon-button"
                  aria-label="Notifications"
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
              <summary>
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
        <footer className="app-footer">
          StockPilot AI <span>Traceable storage. Explainable decisions.</span>
          <span>Business dates: Asia/Dhaka</span>
        </footer>
      </div>
    </div>
  );
}
