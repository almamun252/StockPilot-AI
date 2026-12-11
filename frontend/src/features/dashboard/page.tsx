import { useDemo } from "@/features/demo/demo";
import { useState, useEffect } from "react";
import { useQueries } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import {
  Boxes,
  Receipt,
  TrendingUp,
  Warehouse,
  ArrowUpRight,
  ClipboardCheck,
  Leaf,
  Sparkles,
} from "lucide-react";
import { useSession, customer, finance } from "@/features/auth/session";
import { useApi } from "@/hooks/data";
import {
  PageHeading,
  Card,
  Stat,
  DataTable,
  ErrorPanel,
  Empty,
  Badge,
  Loading,
} from "@/components/common";
import { QueryCard } from "@/components/resources";
import { Reference } from "@/components/forms";
import { Chart } from "@/components/charts";
import { Button } from "@/components/ui/button";
import { rows, params, api } from "@/api/client";
import { amount, date } from "@/utils/format";
import type { Entity, Page, Recommendation } from "@/types/api";
import { AdviceCard } from "@/features/advisor/page";
function SnapshotAdvisor() {
  const [batch, setBatch] = useState("");
  const advice = useApi<Recommendation>(
    batch ? `/batches/${batch}/recommendations/latest` : "",
    !!batch,
  );
  return (
    <Card
      title="Latest available advice"
      aside={
        <Link className="text-link" to="/advisor">
          Advisor <ArrowUpRight size={14} />
        </Link>
      }
    >
      <Reference path="/batches" value={batch} onChange={setBatch} />
      {advice.isLoading && batch ? (
        <Loading />
      ) : advice.data ? (
        <>
          <div className="advice-meta">
            <Badge value={advice.data.origin} />
            <Badge value={advice.data.action} />
          </div>
          <p>{advice.data.explanation}</p>
          <small className="muted">
            {advice.data.isCurrent
              ? "Current recorded context"
              : "Historical or stale context"}
          </small>
        </>
      ) : (
        <Empty
          text="Choose a batch"
          description="Read existing advice without generating a provider request."
        />
      )}
      {batch && advice.error && (
        <p className="muted">
          No accessible recommendation is available for this batch.
        </p>
      )}
    </Card>
  );
}
export function DashboardPage() {
  const { user } = useSession();
  const admin = user?.role === "SYSTEM_ADMIN",
    money = finance(user!.role),
    own = customer(user!.role);
  const stock = useApi<Entity[]>(
    "/inventory/summary?group=total&status=ACTIVE",
    !admin,
  );
  const distribution = useApi<Entity[]>(
    "/inventory/summary?group=product&status=ACTIVE&size=100",
    !admin,
  );
  const batches = useApi<Page<Entity>>("/batches?status=ACTIVE&size=5", !admin);
  const requests = useApi<Page<Entity>>("/storage-requests?size=5", !admin);
  const financial = useApi<Entity>("/financial-summary", money || admin);
  const sales = useApi<Entity>("/sales-summary", money);
  const recentSales = useApi<Entity[]>("/sales?size=10", money);
  const invoices = useApi<Entity[]>("/invoices?size=10", money);
  const warehouses = useApi<Page<Entity>>("/warehouses?size=5");
  const pending = useApi<Page<Entity>>("/users?status=PENDING&size=5", admin);
  const ai = useApi<Entity>("/ai/availability", admin);
  const notifications = useApi<Entity>("/notifications?size=5", !admin);
  const total = stock.data?.[0];
  const costs = sales.data
    ? ["initial", "storage", "transport", "other"].map((key) => ({
        name: key,
        amount: sales.data![key + "Bdt"],
      }))
    : [];
  return (
    <>
      <PageHeading
        title={
          admin
            ? "Administration overview"
            : own
              ? "Your storage overview"
              : "Operations overview"
        }
        description={`${date(new Date().toISOString())} · ${own ? "Your produce, storage costs and next decisions." : admin ? "Access, infrastructure and trusted market data." : "Scoped stock activity and physical warehouse workflows."}`}
        action={
          <Button variant="secondary" asChild>
            <Link to={admin ? "/users" : own ? "/requests" : "/inventory"}>
              {admin
                ? "Review users"
                : own
                  ? "Storage requests"
                  : "Open inventory"}
              <ArrowUpRight size={16} />
            </Link>
          </Button>
        }
      />
      <div className="welcome-strip">
        <div className="welcome-icon">
          <Leaf size={24} />
        </div>
        <div>
          <h2>
            {admin
              ? "A clear view of your platform."
              : own
                ? "Every batch has a story. Keep yours in view."
                : "Keep the warehouse moving, with confidence."}
          </h2>
          <p>
            {admin
              ? "Manage approved capabilities without exposing private customer financial data."
              : "Physical operations, financial obligations and market evidence — in one workspace."}
          </p>
        </div>
        <span className="live-label">AUTHORITATIVE API DATA</span>
      </div>
      <div className="stats">
        {admin ? (
          <>
            <Stat
              title="Pending approvals"
              value={pending.data?.total}
              note="Customer accounts awaiting activation"
              icon={<ClipboardCheck />}
            />
            <Stat
              title="Warehouses"
              value={warehouses.data?.total}
              note="Configured warehouse records"
              icon={<Warehouse />}
            />
            <Stat
              title="Storage invoiced"
              value={financial.data ? amount(financial.data.storageBdt) : null}
              note="Warehouse service charges, not customer sales"
              icon={<Receipt />}
            />
            <Stat
              title="AI configuration"
              value={ai.data?.status}
              note="Configuration status; not live verification"
              icon={<Sparkles />}
            />
          </>
        ) : (
          <>
            <Stat
              title="Stored inventory"
              value={total ? amount(total.quantityKg, "kg") : null}
              note="Active batches · server summary"
              icon={<Boxes />}
            />
            <Stat
              title="Active storage batches"
              value={total?.batchCount}
              note="Remaining quantity above zero"
              icon={<Warehouse />}
            />
            <Stat
              title={own ? "Outstanding payments" : "Visible warehouses"}
              value={
                own
                  ? financial.data
                    ? amount(financial.data.outstandingBdt)
                    : null
                  : warehouses.data?.total
              }
              note={
                own
                  ? "Issued invoice obligations"
                  : "Visible facility catalogue; operations require assignment"
              }
              icon={<Receipt />}
            />
            <Stat
              title={money ? (user?.role==="WAREHOUSE_MANAGER"?"Customer realized profit":"Realized net profit") : "Request queue"}
              value={
                money
                  ? sales.data?.realizedProfitBdt === null
                    ? null
                    : sales.data
                      ? amount(sales.data.realizedProfitBdt)
                      : null
                  : requests.data?.total
              }
              note={
                money
                  ? user?.role==="WAREHOUSE_MANAGER"?"Recorded customer sales, not warehouse revenue.":"Recorded sales only · excludes unrealized estimates"
                  : "Scoped storage requests"
              }
              icon={<TrendingUp />}
            />
          </>
        )}
      </div>
      <ErrorPanel error={admin ? pending.error : stock.error} />
      {money && (
        <div className="summary-strip">
          <span>
            Accrued unbilled storage{" "}
            <strong>{amount(financial.data?.accruedUnbilledBdt)}</strong>
          </span>
          <span>
            Recorded sales revenue{" "}
            <strong>{amount(sales.data?.revenueBdt)}</strong>
          </span>
          <span>
            Cost completeness <Badge value={sales.data?.costCompleteness} />
          </span>
        </div>
      )}
      <div className="two-col">
        {admin ? (
          <>
            <Card
              title="Pending customer approvals"
              aside={
                <Link className="text-link" to="/users">
                  View users →
                </Link>
              }
            >
              <ErrorPanel error={pending.error} />
              <DataTable
                data={rows(pending.data)}
                columns={["displayName", "role", "status"].map((key) => ({
                  key,
                }))}
              />
            </Card>
            <Card title="Platform financial information">
              <ErrorPanel error={financial.error} />
              <dl className="details">
                {[
                  "issuedBdt",
                  "collectedBdt",
                  "outstandingBdt",
                  "handlingBdt",
                ].map((key) => (
                  <div key={key}>
                    <dt>{key.replace("Bdt", "")}</dt>
                    <dd>{amount(financial.data?.[key])}</dd>
                  </div>
                ))}
              </dl>
            </Card>
          </>
        ) : (
          <>
            <Chart
              title="Inventory distribution · kg"
              data={(distribution.data || []).map((v) => ({
                name: String(v.groupId).slice(0, 8),
                quantityKg: v.quantityKg,
              }))}
              x="name"
              series={["quantityKg"]}
              kind="donut"
              note="Product references; grouped quantities returned by the backend."
            />
            <Card
              title="Warehouse occupancy"
              aside={
                <Link className="text-link" to="/warehouses">
                  View warehouses →
                </Link>
              }
            >
              <ErrorPanel error={warehouses.error} />
              {rows(warehouses.data).map((w) => (
                <div className="occupancy" key={String(w.id)}>
                  <div>
                    <strong>{String(w.name)}</strong>
                    <small>
                      {amount(w.occupiedCapacityKg, "kg")} /{" "}
                      {amount(w.capacityKg, "kg")}
                    </small>
                  </div>
                  <progress
                    aria-label={`${w.name} occupancy`}
                    value={Number(w.occupiedCapacityKg) || 0}
                    max={Number(w.capacityKg) || 1}
                  />
                  <small>
                    Available {amount(w.availableCapacityKg, "kg")} ·{" "}
                    <Badge value={w.active ? "ACTIVE" : "INACTIVE"} />
                  </small>
                </div>
              ))}
              {!rows(warehouses.data).length && <Empty />}
            </Card>
          </>
        )}
      </div>
      {money && (
        <div className="two-col">
          <Chart
            title="Recent issued invoice totals · BDT"
            data={(invoices.data || [])
              .filter((i) => i.status === "ISSUED")
              .map((i) => ({
                date: String(i.issuedAt || "").slice(0, 10),
                invoicedBdt: i.totalBdt,
              }))}
            x="date"
            series={["invoicedBdt"]}
            kind="area"
            note="Individual issued invoice totals, including recorded fees. Not a calculated daily aggregate."
          />
          <Chart
            title="Allocated realized sale costs · BDT"
            data={costs}
            x="name"
            series={["amount"]}
            kind="donut"
            note="Recorded cost allocations. Unallocated owner fees are disclosed separately by the server."
          />
        </div>
      )}
      <div className="two-col">
        {!admin && (
          <Card
            title={own ? "Recent storage requests" : "Storage request queue"}
            aside={
              <Link className="text-link" to="/requests">
                View queue →
              </Link>
            }
          >
            <ErrorPanel error={requests.error} />
            <DataTable
              data={rows(requests.data)}
              columns={["id", "quantityKg", "status"].map((key) => ({ key }))}
            />
          </Card>
        )}
        {money ? (
          <SnapshotAdvisor />
        ) : admin ? (
          <QueryCard title="AI availability" path="/ai/availability" />
        ) : (
          <Card title="Operational boundaries">
            <h3>Inspect. Confirm. Record.</h3>
            <p>
              Receiving inspections and physical deposits are separate from
              manager approval. A request does not reserve warehouse capacity.
            </p>
            <Link className="text-link" to="/quality">
              Open quality monitoring →
            </Link>
          </Card>
        )}
      </div>
      {!admin && <OperationalEvidence batches={rows(batches.data)} />}{" "}
      {own && <DashboardMarket />}{" "}
      {money && (
        <Chart
          title="Recent recorded sales · BDT"
          data={(recentSales.data || []).map((s) => ({
            date: String(s.sold_at).slice(0, 10),
            revenueBdt: s.revenueBdt,
            realizedProfitBdt: s.realizedProfitBdt,
          }))}
          x="date"
          series={["revenueBdt", "realizedProfitBdt"]}
          kind="bar"
        />
      )}
      {!admin && (
        <Card
          title="Recent notifications"
          aside={
            <Link className="text-link" to="/notifications">
              All notifications →
            </Link>
          }
        >
          {Array.isArray(notifications.data?.items) &&
          (notifications.data.items as Entity[]).length ? (
            (notifications.data!.items as Entity[]).map((n) => (
              <div className="recent-alert" key={String(n.id)}>
                <Badge value={n.kind} />
                <p>{String(n.message)}</p>
                <time>{date(n.created_at)}</time>
              </div>
            ))
          ) : (
            <Empty text="No current notifications" />
          )}
        </Card>
      )}
      <div className="market-callout">
        <ChartNoAxesCombinedIcon />
        <div>
          <h3>Follow the evidence behind the price.</h3>
          <p>
            Select a product, location and price type to view actual
            observations and explicitly labeled forecasts.
          </p>
        </div>
        <Button variant="secondary" asChild>
          <Link to="/market">
            Market intelligence <ArrowUpRight size={15} />
          </Link>
        </Button>
      </div>
    </>
  );
}
function ChartNoAxesCombinedIcon() {
  return <TrendingUp size={28} />;
}

function OperationalEvidence({ batches }: { batches: Entity[] }) {
  const risks = useQueries({
    queries: batches.slice(0, 5).map((b) => ({
      queryKey: ["api", `/batches/${b.id}/risk`],
      queryFn: () => api<Entity>(`/batches/${b.id}/risk`),
      retry: false,
      staleTime: 30000,
    })),
  });
  const withdrawals = useApi<Entity[]>("/withdrawals?size=5");
  const readings = risks.flatMap((q, i) =>
    q.data
      ? [
          {
            batch: String(batches[i].id),
            level: q.data.level,
            reasons: q.data.reasons,
          },
        ]
      : [],
  );
  const frequencies = readings.reduce<Record<string, number>>(
    (map, r) => ({
      ...map,
      [String(r.level)]: (map[String(r.level)] || 0) + 1,
    }),
    {},
  );
  return (
    <div className="two-col">
      <Chart
        title="Quality risk distribution · visible sample"
        data={Object.entries(frequencies).map(([name, count]) => ({
          name,
          count,
        }))}
        x="name"
        series={["count"]}
        kind="donut"
        note="Counts only returned assessments for up to five displayed active batches. No missing assessment is treated as low risk."
      />
      <Card title="Recent withdrawal statuses">
        <ErrorPanel error={withdrawals.error} />
        <DataTable
          data={withdrawals.data || []}
          columns={["id", "quantityKg", "status"].map((key) => ({ key }))}
        />
        <Link className="text-link" to="/withdrawals">
          Open withdrawal history →
        </Link>
      </Card>
    </div>
  );
}

function DashboardMarket() {
  const demo = useDemo();
  const [product, setProduct] = useState("");
  const [market, setMarket] = useState("");
  const to = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Dhaka",
  }).format(new Date());
  const from = new Date(Date.parse(to + "T00:00:00Z") - 30 * 86400000)
    .toISOString()
    .slice(0, 10);
  useEffect(() => {
    if (demo.data?.enabled) {
      const s = demo.data.scenarios?.[0];
      if (s) {
        setProduct(s.productId);
        setMarket(s.marketId);
      }
    }
  }, [demo.data?.enabled]);
  const q = useApi<Entity>(
    product && market
      ? "/market-analysis" +
          params({
            productId: product,
            marketId: market,
            priceType: "WHOLESALE",
            provenance: demo.data?.enabled ? "SIMULATED" : "ACTUAL",
            from,
            to,
          })
      : "",
    !!(product && market),
  );
  return (
    <Card title="Observed wholesale market evidence">
      <div className="form-grid">
        <label>
          Product
          <Reference path="/products" value={product} onChange={setProduct} />
        </label>
        <label>
          Market
          <Reference path="/markets" value={market} onChange={setMarket} />
        </label>
      </div>
      <ErrorPanel error={q.error} />
      {q.data ? (
        <Chart
          title="Actual historical prices · BDT/kg"
          data={Array.isArray(q.data.series) ? (q.data.series as Entity[]) : []}
          x="observed_on"
          series={["priceBdtPerKg"]}
          note="Observed dates are shown as returned. Historical values are not live quotes or forecasts."
        />
      ) : (
        <Empty
          text="Select market evidence"
          description="Choose a product and location; no market valuation is invented."
        />
      )}
    </Card>
  );
}
