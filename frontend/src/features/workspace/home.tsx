import {MarketHome} from "@/features/v8/markets";
import {HomeV4} from "@/features/v4/products";
import {
  useOwnedWorkspace,
  OwnedProductSummary,
} from "@/features/owned/shared";
import { OwnerWorkspace, AlertsPanel } from "@/features/owned/business";
import { lazy } from "react";
import { Link } from "react-router-dom";
import {
  Leaf,
  Plus,
  ShoppingBasket,
  ChartNoAxesCombined,
  Sparkles,
  Boxes,
  ClipboardCheck,
  Truck,
  Receipt,
  Users,
  Warehouse,
  ArrowUpRight,
} from "lucide-react";
import { useSession, customer } from "@/features/auth/session";
import { useLocale } from "@/i18n/provider";
import { useApi } from "@/hooks/data";
import type { Entity, Page } from "@/types/api";
import { rows } from "@/api/client";
import { Card, Stat, Badge, ErrorPanel } from "@/components/common";
import { amount } from "@/utils/format";
import { ActionCard, TextLink, Advanced } from "./shared";
const DashboardPage = lazy(() =>
  import("@/features/dashboard/page").then((m) => ({
    default: m.DashboardPage,
  })),
);
export function RoleHome() { const {user}=useSession(); return ["MARKET_REPRESENTATIVE","MARKET_ADMIN"].includes(user?.role || "")?<MarketHome/>:customer(user!.role)?<HomeV4/>:<OperationalHome/>; }
function OperationalHome() {
  const { user } = useSession();
  const workspace = useOwnedWorkspace();
  const { t } = useLocale();
  const own = customer(user!.role),
    admin = user!.role === "SYSTEM_ADMIN",
    manager = user!.role === "WAREHOUSE_MANAGER";
  const stock = useApi<Entity[]>(
    "/inventory/summary?group=total&status=ACTIVE",
    !admin,
  );
  const money = useApi<Entity>("/financial-summary", own || manager || admin);
  const sales = useApi<Entity>("/sales-summary", own);
  const notices = useApi<Page<Entity>>("/notifications?size=5", !admin);
  const submitted = useApi<Page<Entity>>(
    "/storage-requests?status=SUBMITTED&size=1",
    !own && !admin,
  );
  const approved = useApi<Page<Entity>>(
    "/storage-requests?status=APPROVED&size=1",
    !own && !admin,
  );
  const pending = useApi<Page<Entity>>("/users?status=PENDING&size=1", admin);
  const active = useApi<Page<Entity>>("/users?status=ACTIVE&size=1", admin);
  const facilities = useApi<Page<Entity>>("/warehouses?size=3", admin);
  const withdrawals = useApi<Entity[]>(
    "/withdrawals?status=" + (manager ? "SUBMITTED" : "APPROVED") + "&size=100",
    !own && !admin,
  );
  const total = stock.data?.[0];
  const actions = admin
    ? [
        [
          "/users?status=PENDING",
          "Approve new accounts",
          "Review people waiting to join.",
          <Users />,
        ],
        [
          "/warehouses",
          "Set up warehouses",
          "Manage facilities, teams and storage.",
          <Warehouse />,
        ],
        [
          "/products",
          "Manage products",
          "Keep your product catalog up to date.",
          <Leaf />,
        ],
        [
          "/market",
          "Manage market data",
          "Review observations and import price history.",
          <ChartNoAxesCombined />,
        ],
      ]
    : own
      ? [
          [
            "/add-products",
            "Add Products",
            "Request storage for your agricultural products.",
            <Plus />,
          ],
          [
            "/sell",
            "Sell Products",
            "Review your stock and arrange collection or sale.",
            <ShoppingBasket />,
          ],
          [
            "/prices",
            "Check Market Prices",
            "See available prices and recent trends.",
            <ChartNoAxesCombined />,
          ],
          [
            "/advice",
            "Get Smart Advice",
            "Compare selling now with waiting.",
            <Sparkles />,
          ],
        ]
      : [
          [
            "/requests?status=SUBMITTED",
            manager ? "Review incoming requests" : "Inspect incoming products",
            "Open the queue and check the next required action.",
            <ClipboardCheck />,
          ],
          [
            "/requests?status=APPROVED",
            "Receive & Store",
            "Record receiving checks and complete deposits.",
            <Boxes />,
          ],
          [
            "/withdrawals?status=" + (manager ? "SUBMITTED" : "APPROVED"),
            manager ? "Review collection requests" : "Give products back",
            "Keep approval and physical handover separate.",
            <Truck />,
          ],
          [
            "/quality",
            "Check product condition",
            "Record inspections and review quality warnings.",
            <Leaf />,
          ],
        ];
  return (
    <>
      {!!workspace.data?.warehouses.length && <OwnerWorkspace />}
      <section className={"role-welcome " + (own ? "customer-welcome" : "")}>
        <div>
          <p className="welcome-name">
            {t("Welcome")}, {user!.displayName}
          </p>
          <h1>
            {t(
              admin
                ? "System Overview"
                : manager
                  ? "Today’s Tasks"
                  : user!.role === "WAREHOUSE_STAFF"
                    ? "Your physical work today"
                    : user!.role === "TRADER"
                      ? "Your business, at a glance"
                      : "What would you like to do today?",
            )}
          </h1>
          <p>
            {t(
              admin
                ? "Keep people, facilities and market records organized."
                : manager
                  ? "Review requests, coordinate receiving and keep warehouse work moving."
                  : user!.role === "WAREHOUSE_STAFF"
                    ? "Inspect goods, confirm receiving and record physical handovers."
                    : user!.role === "TRADER"
                      ? "Manage commercial stock, recorded sales and your next selling decision."
                      : "Store your harvest, follow your products and choose your next step.",
            )}
          </p>
        </div>
        <span className="workspace-tag">{t(user!.role)}</span>
      </section>
      <div className="goal-grid">
        {actions.map(([to, title, description, icon]) => (
          <ActionCard
            key={String(to)}
            to={String(to)}
            title={String(title)}
            description={String(description)}
            icon={icon}
          />
        ))}
      </div>
      {own && (
        <>
          <OwnedProductSummary />
          <h2>{t("Registered warehouse overview")}</h2>
        </>
      )}
      <div className="stats-grid v2-stats">
        {admin ? (
          <>
            <Stat
              title="Pending account approvals"
              value={pending.data?.total}
              note={t("Accounts waiting for review")}
              icon={<Users />}
            />
            <Stat
              title="Active users"
              value={active.data?.total}
              note={t("Approved and active accounts")}
              icon={<Users />}
            />
            <Stat
              title="Warehouses"
              value={facilities.data?.total}
              note={t("Facilities in the catalog")}
              icon={<Warehouse />}
            />
            <Stat
              title="Collected storage revenue"
              value={amount(money.data?.collectedBdt)}
              note={t("Recorded warehouse receipts")}
              icon={<Receipt />}
            />
          </>
        ) : own ? (
          <>
            <Stat
              title="Stored products"
              value={amount(total?.quantityKg, "kg")}
              note={t("Currently in storage")}
              icon={<Boxes />}
            />
            <Stat
              title="Active batches"
              value={total?.batchCount}
              note={t("Batches with remaining products")}
              icon={<Leaf />}
            />
            <Stat
              title="Outstanding bills"
              value={amount(money.data?.outstandingBdt)}
              note={t("Storage bills still to be paid")}
              icon={<Receipt />}
            />
            <Stat
              title="Realized profit"
              value={amount(sales.data?.realizedProfitBdt)}
              note={t("Recorded sales only; not a forecast")}
              icon={<ShoppingBasket />}
            />
          </>
        ) : (
          <>
            <Stat
              title="Requests to review"
              value={submitted.data?.total}
              note={t("Submitted requests in your warehouse scope")}
              icon={<ClipboardCheck />}
            />
            <Stat
              title="Approved for receiving"
              value={approved.data?.total}
              note={t("Receiving and storage still to be completed")}
              icon={<Boxes />}
            />
            <Stat
              title={manager ? "Collection requests" : "Approved collections"}
              value={
                withdrawals.data?.length === 100
                  ? "100+"
                  : withdrawals.data?.length
              }
              note={t("In the current task list")}
              icon={<Truck />}
            />
            {manager ? (
              <Stat
                title="Collected storage revenue"
                value={amount(money.data?.collectedBdt)}
                note={t("Warehouse receipts, not customer profit")}
                icon={<Receipt />}
              />
            ) : (
              <Stat
                title="Stored products"
                value={amount(total?.quantityKg, "kg")}
                note={t("Products within your assigned warehouses")}
                icon={<Boxes />}
              />
            )}
          </>
        )}
      </div>
      <ErrorPanel
        error={own ? stock.error : admin ? pending.error : submitted.error}
      />
      <div className="two-col">
        <Card title="What you can do here">
          <ol className="help-steps">
            {(admin
              ? [
                  "Approve customer accounts before they can use storage.",
                  "Configure warehouses, products, units and team assignments.",
                  "Review market observations and financial reports.",
                ]
              : own
                ? [
                    "Choose Store Products to request storage.",
                    "Track approval, inspection and receiving in My Requests.",
                    "After storage, use My Products to request collection or explore selling.",
                    "A sale is recorded only after physical release or an approved direct-sale operation.",
                  ]
                : [
                    "Open a task queue to view the customer, product and current status.",
                    "Complete only the actions available for your role.",
                    "Receiving, approval, deposit and release are separate recorded steps.",
                  ]
            ).map((text) => (
              <li key={text}>{t(text)}</li>
            ))}
          </ol>
          <TextLink to="/help">{t("How to use StockPilot")}</TextLink>
        </Card>
        <Card
          title={
            own
              ? "Your money at a glance"
              : admin
                ? "Next administrative steps"
                : "Attention & updates"
          }
        >
          {own ? (
            <>
              <div className="financial-pair">
                <span>{t("Recorded sales revenue")}</span>
                <strong>{amount(sales.data?.revenueBdt)}</strong>
              </div>
              <div className="financial-pair">
                <span>{t("Accrued storage expenses")}</span>
                <strong>{amount(money.data?.accruedUnbilledBdt)}</strong>
              </div>
              <p className="muted">
                {t(
                  "Actual recorded results are separate from estimated future profit.",
                )}
              </p>
              <TextLink to="/bills">{t("Bills & Profit")}</TextLink>
            </>
          ) : admin ? (
            <>
              <p>{t("Start with pending accounts or open warehouse setup.")}</p>
              <TextLink to="/users?status=PENDING">
                {t("Review pending accounts")}
              </TextLink>
            </>
          ) : (
            <>
              <p>
                {t(
                  "Your queues contain only operations available within your warehouse assignments.",
                )}
              </p>
              {rows(notices.data).map((n) => (
                <p key={String(n.id)} className="notice-line">
                  {t(String(n.message))}
                </p>
              ))}
              <TextLink to="/notifications">{t("View notifications")}</TextLink>
            </>
          )}
        </Card>
      </div>
      {own && (
        <Card title="Important updates">
          {rows(notices.data).length ? (
            rows(notices.data).map((n) => (
              <div className="notice-line" key={String(n.id)}>
                <Badge value={n.kind || n.type || "Update"} />
                <span>{t(String(n.message))}</span>
              </div>
            ))
          ) : (
            <p>{t("No new updates. Your next actions are shown above.")}</p>
          )}
          <Link className="text-link" to="/notifications">
            {t("View all updates")}
            <ArrowUpRight size={16} />
          </Link>
        </Card>
      )}
      {own && <AlertsPanel />}
      <Advanced title="Reports and detailed overview">
        <DashboardPage />
      </Advanced>
    </>
  );
}
export function HelpPage() {
  const { t } = useLocale();
  const { user } = useSession();
  return (
    <>
      <h1>{t("How to use StockPilot")}</h1>
      <Card title="Your next steps">
        <ol className="help-steps">
          {(customer(user!.role)
            ? [
                "Choose Store Products to request storage.",
                "Track approval, inspection and receiving in My Requests.",
                "After storage, use My Products to request collection or explore selling.",
                "A sale is recorded only after physical release or an approved direct-sale operation.",
              ]
            : [
                "Open a task queue to view the customer, product and current status.",
                "Complete only the actions available for your role.",
                "Receiving, approval, deposit and release are separate recorded steps.",
              ]
          ).map((s) => (
            <li key={s}>{t(s)}</li>
          ))}
        </ol>
        <p>
          {t(
            "Manual receipts are recorded by authorized warehouse managers. There is no online payment gateway.",
          )}
        </p>
        <p>
          {t(
            "Advice never sells or collects products automatically. You remain in control.",
          )}
        </p>
      </Card>
    </>
  );
}
