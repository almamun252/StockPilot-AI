import { useLocalizedValidation } from "@/hooks/validation";
import { useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { Plus, UserRound } from "lucide-react";
import { useLocale } from "@/i18n/provider";
import { usePasswordPolicy } from "@/features/auth/password-policy";
import { Button } from "@/components/ui/button";
import { PageHeading, ErrorPanel, Loading } from "@/components/common";
import { Steps, useCommand } from "@/features/workspace/shared";
import { date } from "@/utils/format";
import type { Entity } from "@/types/api";
import { enabled, matches, useMarketWorkspace, useNumber } from "./markets";

export function Representatives() {
  const data = useMarketWorkspace(),
    { t } = useLocale(),
    number = useNumber(),
    [query] = useSearchParams();
  const [search, setSearch] = useState("");
  const active =
    data.people.data?.items.filter((p) => p.status === "ACTIVE") || [];
  const unassigned = data.markets.filter(
    (m) => enabled(m.active) && !data.assigned(m.id).length,
  ).length;
  const selectedMarket = query.get("market");
  const list = (data.people.data?.items || []).filter((p) =>
    [p.displayName, p.email]
      .join(" ")
      .toLocaleLowerCase()
      .includes(search.toLocaleLowerCase()),
  );
  return (
    <section className="market-workspace">
      <PageHeading
        title="Market Representatives"
        description=""
        action={
          list.length > 0 && (
            <Button asChild>
              <Link to="/users/representatives/new">
                <Plus size={16} />
                {t("Add Representative")}
              </Link>
            </Button>
          )
        }
      />
      {data.loading ? (
        <Loading />
      ) : (
        <dl className="market-metrics card">
          <div>
            <dt>{t("Active representatives")}</dt>
            <dd>{number(active.length)}</dd>
          </div>
          <div>
            <dt>{t("Markets without active representatives")}</dt>
            <dd>{number(unassigned)}</dd>
          </div>
        </dl>
      )}
      <ErrorPanel error={data.error} />
      {(data.people.data?.items.length || 0) > 0 && (
        <input
          type="search"
          className="market-search"
          aria-label={t("Search representatives")}
          placeholder={t("Search representatives")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
      )}
      <div className="market-list">
        {list.map((person) => {
          const assigned = data.markets.filter((m) =>
            data.assignments.some(
              (a) =>
                a.market_id === m.id &&
                a.representative_id === person.id &&
                enabled(a.active),
            ),
          );
          const latest = data.reports.find(
            (r) => r.submitted_by === person.id && r.state !== "DRAFT",
          );
          return (
            <article className="market-row" key={person.id}>
              <Link
                className="market-row-main"
                to={
                  "/market-representatives/" +
                  person.id +
                  (selectedMarket ? "?market=" + selectedMarket : "")
                }
              >
                <span className="market-icon">
                  <UserRound size={18} />
                </span>
                <span>
                  <strong>{String(person.displayName)}</strong>
                  <small>
                    {number(assigned.length)} ·{" "}
                    {assigned.map(data.name).join(", ") ||
                      t("No markets assigned")}
                  </small>
                  {latest && (
                    <small>
                      {t("Last Updated")}: {date(latest.submitted_at)}
                    </small>
                  )}
                </span>
                <span className="market-status">
                  {t(person.status === "ACTIVE" ? "Active" : "Inactive")}
                </span>
              </Link>
            </article>
          );
        })}
      </div>
      {!list.length && !data.loading && (
        <div className="v7-empty">
          <p>
            {t(
              search
                ? "No representatives match your search"
                : "No representatives yet",
            )}
          </p>
          <Button asChild>
            <Link to="/users/representatives/new">
              {t("Add Representative")}
            </Link>
          </Button>
        </div>
      )}
    </section>
  );
}
export function RepresentativeDetails() {
  const validation=useLocalizedValidation();
  const { id } = useParams(),
    [query] = useSearchParams(),
    data = useMarketWorkspace(),
    { t } = useLocale(),
    command = useCommand();
  const [reason, setReason] = useState(""),
    [search, setSearch] = useState("");
  const person = data.people.data?.items.find((p) => p.id === id);
  if (!person) return <ErrorPanel error={data.error} />;
  const markets = data.markets
    .filter((m) => matches(m, search))
    .sort(
      (a, b) =>
        Number(b.id === query.get("market")) -
        Number(a.id === query.get("market")),
    );
  return (
    <section className="market-workspace">
      <Link to="/market-representatives">← {t("Representatives")}</Link>
      <PageHeading
        title={String(person.displayName)}
        translateTitle={false}
        description=""
      />
      <section className="card">
        <p>
          {String(person.email)} ·{" "}
          {t(person.status === "ACTIVE" ? "Active" : "Inactive")}
        </p>
        <Button asChild variant="secondary">
          <Link to={"/users?record=" + id}>{t("Edit Account")}</Link>
        </Button>
        <form {...validation}
          onSubmit={(e) => {
            e.preventDefault();
            if (window.confirm(t("Confirm account status change?")))
              void command.run("/users/" + id + "/status", {
                status: person.status === "ACTIVE" ? "SUSPENDED" : "ACTIVE",
                reason,
              });
          }}
        >
          <label className="field">
            {t("Reason")}
            <input
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              required
              maxLength={254}
            />
          </label>
          <Button type="submit" disabled={command.pending}>
            {t(person.status === "ACTIVE" ? "Deactivate" : "Activate")}
          </Button>
        </form>
      </section>
      <section className="card">
        <h2>{t("Manage Assignments")}</h2>
        <input
          className="market-search"
          type="search"
          aria-label={t("Search markets")}
          placeholder={t("Search markets")}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <ul className="market-checkbox-list">
          {markets.map((m) => {
            const checked = data.assignments.some(
              (a) =>
                a.market_id === m.id &&
                a.representative_id === id &&
                enabled(a.active),
            );
            return (
              <li key={m.id}>
                <label>
                  <input
                    type="checkbox"
                    checked={checked}
                    disabled={
                      command.pending ||
                      (!checked &&
                        (!enabled(m.active) || person.status !== "ACTIVE"))
                    }
                    onChange={(e) =>
                      void command.run("/v5/assignments", {
                        representativeId: id,
                        marketId: m.id,
                        active: e.target.checked,
                      })
                    }
                  />{" "}
                  {data.name(m)} <small>{data.region(m)}</small>
                </label>
              </li>
            );
          })}
        </ul>
      </section>
      <ErrorPanel error={command.error} />
    </section>
  );
}
export function RepresentativeWizard() {
  const validation=useLocalizedValidation();
  const data = useMarketWorkspace(),
    { t } = useLocale(),
    number = useNumber(),
    policy = usePasswordPolicy(),
    command = useCommand();
  const [step, setStep] = useState(0),
    [name, setName] = useState(""),
    [email, setEmail] = useState(""),
    [password, setPassword] = useState(""),
    [search, setSearch] = useState(""),
    [region, setRegion] = useState("");
  const [selected, setSelected] = useState<string[]>([]),
    [created, setCreated] = useState<Entity>(),
    [assigned, setAssigned] = useState<string[]>([]),
    [failed, setFailed] = useState<string[]>([]),
    [busy, setBusy] = useState(false),
    [done, setDone] = useState(false);
  const markets = data.markets.filter((m) => enabled(m.active));
  const regions = [...new Set(markets.map(data.region).filter(Boolean))].sort();
  async function create() {
    if (busy || done || !selected.length) return;
    setBusy(true);
    try {
      const user =
        created ||
        (await command.run<Entity>("/users", {
          email,
          displayName: name,
          password,
          role: "MARKET_REPRESENTATIVE",
        }));
      if (!user) return;
      setCreated(user);
      setPassword("");
      const successes = [...assigned],
        errors: string[] = [];
      for (const marketId of selected.filter((id) => !successes.includes(id))) {
        const result = await command.run("/v5/assignments", {
          marketId,
          representativeId: user.id,
          active: true,
        });
        if (result) successes.push(marketId);
        else errors.push(marketId);
      }
      setAssigned(successes);
      setFailed(errors);
      setDone(errors.length === 0);
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="market-workspace">
      <Link to="/market-representatives">← {t("Representatives")}</Link>
      <PageHeading title="Add Representative" description="" />
      <Steps
        labels={[
          "Account Information",
          "Market Assignment",
          "Review and Create",
        ]}
        current={step}
      />
      {step === 0 && (
        <form {...validation}
          className="card market-form"
          onSubmit={(e) => {
            e.preventDefault();
            setStep(1);
          }}
        >
          <label className="field">
            {t("Full name")}
            <input
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
              maxLength={120}
              autoComplete="name"
            />
          </label>
          <label className="field">
            {t("Email")}
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
              maxLength={254}
              autoComplete="email"
            />
          </label>
          <label className="field">
            {t("Password")}
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              minLength={policy.data?.minimumLength ?? 12}
              maxLength={policy.data?.maximumLength ?? 128}
              required
              autoComplete="new-password"
            />
          </label>
          <Button type="submit" disabled={policy.isLoading}>
            {t("Continue")}
          </Button>
        </form>
      )}
      {step === 1 && (
        <section className="card market-form">
          <strong>
            {t("Selected markets")}: {number(selected.length)}
          </strong>
          <input
            type="search"
            className="market-search"
            aria-label={t("Search markets")}
            placeholder={t("Search markets")}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
          />
          <select
            aria-label={t("Region")}
            value={region}
            onChange={(e) => setRegion(e.target.value)}
          >
            <option value="">{t("All regions")}</option>
            {regions.map((r) => (
              <option key={r}>{r}</option>
            ))}
          </select>
          <ul className="market-checkbox-list">
            {markets
              .filter(
                (m) =>
                  matches(m, search) && (!region || region === data.region(m)),
              )
              .map((m) => (
                <li key={m.id}>
                  <label>
                    <input
                      type="checkbox"
                      checked={selected.includes(String(m.id))}
                      onChange={(e) =>
                        setSelected((old) =>
                          e.target.checked
                            ? [...old, String(m.id)]
                            : old.filter((id) => id !== m.id),
                        )
                      }
                    />{" "}
                    {data.name(m)} <small>{data.region(m)}</small>
                  </label>
                </li>
              ))}
          </ul>
          <div className="actions">
            <Button variant="secondary" onClick={() => setStep(0)}>
              {t("Back")}
            </Button>
            <Button disabled={!selected.length} onClick={() => setStep(2)}>
              {t("Continue")}
            </Button>
          </div>
        </section>
      )}
      {step === 2 && (
        <section className="card market-form">
          <strong>{name}</strong>
          <span>
            {email} · {t("Active")}
          </span>
          <ul>
            {markets
              .filter((m) => selected.includes(String(m.id)))
              .map((m) => (
                <li key={m.id}>
                  {data.name(m)}
                  {failed.includes(String(m.id))
                    ? " · " + t("Assignment failed")
                    : ""}
                </li>
              ))}
          </ul>
          <ErrorPanel error={command.error} />
          {done ? (
            <>
              <p role="status">{t("Representative created and assigned")}</p>
              <Button asChild>
                <Link to={"/market-representatives/" + created?.id}>
                  {t("View Details")}
                </Link>
              </Button>
            </>
          ) : (
            <>
              {created && (
                <p role="alert">
                  {t(
                    "Account created. Some assignments failed. Retry the remaining assignments.",
                  )}
                </p>
              )}
              <div className="actions">
                {!created && (
                  <Button
                    variant="secondary"
                    disabled={busy}
                    onClick={() => setStep(1)}
                  >
                    {t("Edit details")}
                  </Button>
                )}
                <Button
                  disabled={busy || command.pending}
                  onClick={() => void create()}
                >
                  {t(created ? "Retry assignments" : "Confirm creation")}
                </Button>
              </div>
            </>
          )}
        </section>
      )}
    </section>
  );
}
