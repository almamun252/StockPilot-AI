import { useLocalizedValidation } from "@/hooks/validation";
import { useState, type FormEvent } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import {
  Eye,
  EyeOff,
  Sprout,
  ShieldCheck,
  ArrowRight,
  Boxes,
  ChartNoAxesCombined,
} from "lucide-react";
import { api } from "@/api/client";
import { DemoIndicator, QuickDemoAccess } from "@/features/demo/demo";
import { useSession } from "./session";
import { usePasswordPolicy } from "./password-policy";
import { useLocale } from "@/i18n/provider";
import { Button } from "@/components/ui/button";
import { ErrorPanel, PageHeading, Card, Details } from "@/components/common";
import { ActionForm, field } from "@/components/forms";
export function AuthPage({ register = false }: { register?: boolean }) {
  const { user, login } = useSession();
  const policy = usePasswordPolicy(register);
  const { t, language, setLanguage } = useLocale();
  const validation = useLocalizedValidation();
  const navigate = useNavigate();
  const [showPassword, setShowPassword] = useState(false);
  const [role, setRole] = useState("FARMER");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  if (user) return <Navigate to="/" replace />;
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setError(undefined);
    const data = Object.fromEntries(new FormData(e.currentTarget));
    try {
      if (register) {
        await api("/auth/register", {
          method: "POST",
          body: { ...data, role },
        });
        navigate("/pending", { state: { registered: true }, replace: true });
      } else {
        await login(String(data.email), String(data.password));
        navigate("/", { replace: true });
      }
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className={"auth-layout" + (register ? "" : " auth-login")}>
      <section className="auth-story">
        <Link to="/" className="brand">
          <span className="brand-mark">
            <Sprout />
          </span>
          StockPilot <small>AI</small>
        </Link>
        <div>
          <span className="eyebrow">{t("Store. Track. Decide.")}</span>
          <h1>
            {t("Your products.")}
            <br />
            {t("Your next step.")}
          </h1>
          <p>
            {t(
              "A simpler way to manage stored products, explore market prices and plan a sale.",
            )}
          </p>
          <div className="auth-features">
            <span>
              <Boxes />
              Traceable storage
            </span>
            <span>
              <ChartNoAxesCombined />
              Market intelligence
            </span>
            <span>
              <ShieldCheck />
              You stay in control
            </span>
          </div>
        </div>
        <small>Smart Storage and Market Prediction System · Bangladesh</small>
      </section>
      <section className="auth-form">
        <button
          className="language-chip"
          onClick={() => setLanguage(language === "en" ? "bn" : "en")}
        >
          {language === "en" ? "বাংলা" : "English"}
        </button>
        <div className="auth-inner">
          {!register && (
            <div className="login-brand-row">
              <Link to="/" className="brand">
                <span className="brand-mark">
                  <Sprout />
                </span>
                StockPilot <small>AI</small>
              </Link>
              <DemoIndicator />
            </div>
          )}
          <span className="eyebrow">WELCOME TO STOCKPILOT</span>
          <h1>{t(register ? "Create account" : "Sign in")}</h1>
          <p className="muted">
            {t(
              register
                ? "Create your farmer or trader account. The administrator reviews new accounts."
                : "Sign in to store products, follow your stock and plan your next step.",
            )}
          </p>
          {register && (
            <div className="segmented">
              <button
                onClick={() => setRole("FARMER")}
                className={role === "FARMER" ? "selected" : ""}
              >
                {t("Farmer")}
              </button>
              <button
                onClick={() => setRole("TRADER")}
                className={role === "TRADER" ? "selected" : ""}
              >
                {t("Trader")}
              </button>
            </div>
          )}
          {register && <DemoIndicator />}
          <form {...validation} onSubmit={submit}>
            {register && (
              <label>
                {t("Display name")}
                <input
                  name="displayName"
                  required
                  autoComplete="name"
                  maxLength={254}
                />
              </label>
            )}
            <label>
              {t("Email")}
              <input
                name="email"
                type="email"
                required
                autoComplete="email"
                maxLength={254}
              />
            </label>
            <label>
              {t("Password")}
              <input
                name="password"
                type={showPassword ? "text" : "password"}
                required
                minLength={register ? (policy.data?.minimumLength ?? 12) : 1}
                maxLength={128}
                autoComplete={register ? "new-password" : "current-password"}
              />
              <button
                type="button"
                className="password-toggle"
                aria-label={t(showPassword ? "Hide password" : "Show password")}
                onClick={() => setShowPassword(!showPassword)}
              >
                {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}{" "}
                {t(showPassword ? "Hide password" : "Show password")}
              </button>
            </label>
            {register && (
              <>
                <label>
                  {t("Phone")}
                  <input
                    name="phone"
                    required
                    autoComplete="tel"
                    maxLength={254}
                  />
                </label>
                <label>
                  {t("Address")}
                  <textarea
                    name="address"
                    required
                    autoComplete="street-address"
                    maxLength={254}
                  />
                </label>
              </>
            )}
            <ErrorPanel
              signIn={!register}
              error={error || (register ? policy.error : undefined)}
            />
            <Button disabled={busy || (register && !policy.data)} type="submit">
              {busy
                ? t("Please wait…")
                : t(register ? "Create account" : "Sign in")}
              <ArrowRight size={17} />
            </Button>
          </form>
          {!register && <QuickDemoAccess />}
          <p className="auth-switch">
            {register ? "Already registered?" : "New to StockPilot?"}{" "}
            <Link to={register ? "/login" : "/register"}>
              {t(register ? "Sign in" : "Create account")}
            </Link>
          </p>
          <small className="muted">
            Secure sessions. Your account permissions are managed by the Java
            backend.
          </small>
        </div>
      </section>
    </main>
  );
}
export function PendingPage() {
  const { t } = useLocale();
  return (
    <main className="standalone">
      <Sprout size={36} />
      <h1>{t("Account approval pending")}</h1>
      <p>
        {t(
          "Your registration requires administrator activation. You can sign in once your account is active. If already registered, contact your warehouse administrator.",
        )}
      </p>
      <Button asChild>
        <Link to="/login">{t("Sign in")}</Link>
      </Button>
    </main>
  );
}
export function ProfilePage() {
  const { user, restore, logout } = useSession();
  if (!user) return null;
  return (
    <>
      <PageHeading
        title="Profile"
        description="Your account, contact details and session security."
      />
      <div className="two-col">
        <Card title="Account profile">
          <Details data={{ ...user }} omit={["id", "authenticationVersion"]} />
          <ActionForm
            title="Save"
            method="PATCH"
            path="/me"
            fields={[
              field("displayName"),
              field("phone", { required: false }),
              field("address", { required: false }),
            ]}
            initial={{ ...user }}
            onDone={() => void restore()}
          />
        </Card>
        <Card title="Change password">
          <p>
            Changing your password ends this session and revokes prior sessions.
            Sign in again afterward.
          </p>
          <ActionForm
            title="Change password"
            path="/auth/password"
            fields={[
              field("currentPassword", { type: "password" }),
              field("newPassword", {
                type: "password",
              }),
            ]}
            onDone={() => {
              void restore();
            }}
          />
        </Card>
      </div>
    </>
  );
}
