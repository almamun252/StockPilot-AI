import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
async function login(page: Page, role: string) {
  await page.goto(state().web + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page.locator(".sidebar")).toBeVisible();
}
async function get(page: Page, path: string) {
  const r = await page.request.get(state().web + "/api/v1" + path);
  expect(r.ok(), await r.text()).toBeTruthy();
  return r.json();
}
async function post(page: Page, path: string, data: unknown) {
  const csrf = await get(page, "/auth/csrf");
  const r = await page.request.post(state().web + "/api/v1" + path, {
    headers: {
      [csrf.headerName]: csrf.token,
      "Idempotency-Key": crypto.randomUUID(),
    },
    data,
  });
  expect(r.ok(), await r.text()).toBeTruthy();
  return r.json();
}
test("sixth-role reporting, source isolation, review and bilingual market screens", async ({
  page,
  browser,
}) => {
  await login(page, "Market Representative");
  await expect(
    page.getByRole("heading", { name: /Nusrat Jahan/ }),
  ).toBeVisible();
  const dashboard = await get(page, "/v5/reporting");
  expect(dashboard.assignments.length).toBe(2);
  const markets = await get(page, "/v5/catalog/markets?size=100"),
    products = await get(page, "/v5/catalog/products?size=100");
  expect(markets.total).toBeGreaterThanOrEqual(24);
  expect(products.total).toBeGreaterThanOrEqual(30);
  expect(products.items.find((p: any) => p.nameEn === "Potato").nameBn).toBe(
    "আলু",
  );
  await page.goto(state().web + "/update-prices");
  const market = String(dashboard.assignments[0].market_id);
  await page
    .getByRole("combobox", { name: "Market", exact: true })
    .selectOption(market);
  await page.getByLabel("Search products", { exact: true }).fill("Potato");
  const card = page.locator(".v5-entry-grid .card").filter({
    has: page.getByRole("heading", { name: "Potato", exact: true }),
  });
  await expect(card).toHaveCount(1);
  await card.getByLabel("Price", { exact: true }).first().fill("42");
  await page
    .getByRole("button", { name: "Review entered prices", exact: true })
    .click();
  await page
    .getByRole("button", { name: "Publish reports", exact: true })
    .click();
  await expect(page.getByText("Saved entries: 1")).toBeVisible();
  const after = await get(page, "/v5/reporting");
  const report = after.reports.find((r: any) => r.market_id === market);
  expect(report.verification).toBe("UNREVIEWED");
  expect(report.demo_environment).toBe(1);
  const simulated = await get(
    page,
    "/market-analysis?productId=" +
      report.product_id +
      "&marketId=" +
      market +
      "&priceType=WHOLESALE&provenance=SIMULATED&from=2026-06-17&to=" +
      dashboard.today,
  );
  expect(simulated.series.length).toBe(180);
  expect(
    simulated.series.every((x: any) => x.provenance === "SIMULATED"),
  ).toBeTruthy();
  await page.goto(state().web + "/prices?source=ACTUAL");
  await page
    .getByRole("combobox", { name: "Market", exact: true })
    .selectOption(market);
  await expect(
    page.locator(".v6-price-row").filter({hasText:"৳42"}).first(),
  ).toBeVisible();
  const ctx = await browser.newContext(),
    admin = await ctx.newPage();
  await login(admin, "Administrator");
  await admin.goto(state().web + "/my-markets");
  await expect(
    admin.getByText("Market assignments", { exact: true }),
  ).toBeVisible();
  await post(admin, "/v5/review/" + report.id, {
    action: "VERIFY",
    reason: "Isolated demo review",
  });
  const reviewed = await get(admin, "/v5/reporting");
  expect(
    reviewed.reports.find((r: any) => r.id === report.id).verification,
  ).toBe("VERIFIED");
  expect((await get(admin, "/v5/history/" + report.id)).length).toBeGreaterThan(
    1,
  );
  await post(admin, "/v5/assignments", {
    representativeId: report.submitted_by,
    marketId: market,
    active: false,
  });
  const csrf = await get(page, "/auth/csrf");
  const denied = await page.request.post(
    state().web + "/api/v1/v5/reports/publish",
    {
      headers: {
        [csrf.headerName]: csrf.token,
        "Idempotency-Key": crypto.randomUUID(),
      },
      data: { marketId: market, observedOn: dashboard.today, rows: [] },
    },
  );
  expect(denied.status()).toBe(403);
  await ctx.close();
});

test("bilingual selection and compact representative entry", async ({
  page,
}) => {
  await login(page, "Market Representative");
  await page.goto(state().web + "/update-prices");
  const selector = page.getByRole("combobox", { name: "Market", exact: true });
  await expect(selector.locator("option")).toHaveCount(3);
  const selected = await selector.inputValue();
  await page
    .getByRole("textbox", { name: "Search products", exact: true })
    .fill("Potato");
  await expect(
    page.getByText("Previous report", { exact: false }).first(),
  ).toBeVisible();
  await page.getByRole("button", { name: "বাংলা", exact: true }).click();
  await expect(page.locator("main select").first()).toHaveValue(selected);
  await expect(
    page.getByRole("heading", { name: "আলু", exact: true }),
  ).toBeVisible();
  await page.getByRole("button", { name: "EN", exact: true }).click();
  await expect(
    page.getByRole("combobox", { name: "Market", exact: true }),
  ).toHaveValue(selected);
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({
    path: ".e2e/v5-representative-mobile.png",
    fullPage: true,
  });
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBeTruthy();
});

test("assigned market links and saved drafts retain selection across navigation", async ({
  page,
}) => {
  await login(page, "Market Representative");
  const dashboard = await get(page, "/v5/reporting"),
    catalog = await get(page, "/v5/catalog/markets?size=100");
  const market = dashboard.assignments[1].market_id,
    record = catalog.items.find((r: any) => r.id === market);
  await page.goto(state().web + "/my-markets");
  await page
    .locator("main .card")
    .filter({
      has: page.getByRole("heading", { name: record.nameEn, exact: true }),
    })
    .getByRole("link", { name: "Update Prices", exact: true })
    .click();
  await expect(
    page.getByRole("combobox", { name: "Market", exact: true }),
  ).toHaveValue(market);
  await page
    .getByRole("textbox", { name: "Search products", exact: true })
    .fill("Potato");
  const card = page
    .locator(".v5-entry-grid .card")
    .filter({
      has: page.getByRole("heading", { name: "Potato", exact: true }),
    });
  await card
    .getByRole("spinbutton", { name: "Price", exact: true })
    .first()
    .fill("43");
  await page.getByRole("button", { name: "Save draft", exact: true }).click();
  await expect(page.getByText("Saved entries: 1")).toBeVisible();
  await page.goto(state().web + "/market-history");
  await page
    .getByRole("button", { name: "Load draft", exact: true })
    .first()
    .click();
  await expect(page).toHaveURL(/update-prices.*draft=/);
  await expect(
    page.getByRole("combobox", { name: "Market", exact: true }),
  ).toHaveValue(market);
  await expect(
    page
      .locator(".v5-entry-grid .card")
      .filter({
        has: page.getByRole("heading", { name: "Potato", exact: true }),
      })
      .getByRole("spinbutton", { name: "Price", exact: true })
      .first(),
  ).toHaveValue("43");
});
