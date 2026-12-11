import { useState, type FormEvent } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import {
  Sprout,
  ShieldCheck,
  ArrowRight,
  Boxes,
  ChartNoAxesCombined,
} from "lucide-react";
import { api } from "@/api/client";
import { useSession } from "./session";
import { usePasswordPolicy } from "./password-policy";
import { useLocale } from "@/i18n/provider";
import { Button } from "@/components/ui/button";
import { ErrorPanel, PageHeading, Card } from "@/components/common";
import { ActionForm, field } from "@/components/forms";
export function AuthPage({ register = false }: { register?: boolean }) {
  const { user, login } = useSession();
  const policy = usePasswordPolicy(register);
  const { t, language, setLanguage } = useLocale();
  const navigate = useNavigate();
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
    <main className="auth-layout">
      <section className="auth-story">
        <Link to="/" className="brand">
          <span className="brand-mark">
            <Sprout />
          </span>
          StockPilot <small>AI</small>
        </Link>
        <div>
          <span className="eyebrow">FROM STORAGE TO OPPORTUNITY</span>
          <h1>
            Better decisions.
            <br />
            From the ground up.
          </h1>
          <p>
            A clear view of your harvest, your storage, and the market ahead.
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
          <span className="eyebrow">YOUR STOCK. YOUR NEXT MOVE.</span>
          <h1>{t(register ? "Create account" : "Sign in")}</h1>
          <p className="muted">
            {register
              ? "Register as a product owner. Administrator activation is required."
              : "Welcome back to your agricultural workspace."}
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
          <form onSubmit={submit}>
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
                type="password"
                required
                minLength={register ? (policy.data?.minimumLength ?? 12) : 1}
                maxLength={128}
                autoComplete={register ? "new-password" : "current-password"}
              />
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
              error={error || (register ? policy.error : undefined)}
            />
            <Button disabled={busy || (register && !policy.data)} type="submit">
              {busy
                ? "Please wait…"
                : t(register ? "Create account" : "Sign in")}
              <ArrowRight size={17} />
            </Button>
          </form>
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
      <h1>Account approval pending</h1>
      <p>
        Your registration requires administrator activation. You can sign in
        once your account is active. If already registered, contact your
        warehouse administrator.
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
          <dl className="details">
            {Object.entries(user)
              .filter(([, v]) => v !== null)
              .map(([k, v]) => (
                <div key={k}>
                  <dt>{k}</dt>
                  <dd>{v}</dd>
                </div>
              ))}
          </dl>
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
