import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
async function login(page: Page, role = "Farmer") {
  await page.goto(state().web + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page.locator(".sidebar")).toBeVisible();
  await page.waitForLoadState("networkidle");
}
async function post(page: Page, path: string, body: unknown, method = "POST") {
  const csrf = await (
    await page.request.get(state().web + "/api/v1/auth/csrf")
  ).json();
  const response = await page.request.fetch(state().web + "/api/v1" + path, {
    method,
    headers: {
      [csrf.headerName]: csrf.token,
      "Idempotency-Key": crypto.randomUUID(),
    },
    data: body,
  });
  expect(response.ok(), await response.text()).toBeTruthy();
  return response.json();
}
async function prepare(page: Page, complete: boolean) {
  const products = await (
    await page.request.get(state().web + "/api/v1/products?size=100")
  ).json();
  const product =
    products.items.find((p: any) => p.name === "Rice") || products.items[0];
  const location = await post(page, "/v3/locations", {
    name: "V4 test storage " + crypto.randomUUID().slice(0, 6),
    storageType: "HOME",
    environment: "UNKNOWN",
    ventilation: "UNKNOWN",
    active: true,
  });
  return { product, location };
}
test("guided registration, selected-product advice, partial/full sales and accounts", async ({
  page,
}) => {
  await login(page);
  await expect(
    page.locator(".v7-quick-actions").getByRole("link", { name: /Sell Product/ }),
  ).toBeVisible();
  await page
    .locator(".v7-quick-actions")
    .getByRole("link", { name: /Sell Product/ })
    .click();
  await expect(page.locator(".v4-product").first()).toBeVisible();
  await expect(page.locator("#main select")).toHaveCount(0);
  const { product, location } = await prepare(page, true);
  await page.goto(state().web + "/add-products");
  await page.locator(".v7-picker-grid").getByRole("button", { name: product.name, exact: true }).click();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel("Quantity (kg)", { exact: true }).fill("3");
  await page.getByLabel("Total cost (BDT)", { exact: true }).fill("100.01");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("radio", { name: location.name }).check();
  await page
    .locator("details")
    .filter({
      has: page.locator("summary", { hasText: "Additional information" }),
    })
    .locator("summary")
    .click();
  await page.getByLabel("Transport cost (BDT)", { exact: true }).fill("0");
  await page.getByLabel("Handling cost (BDT)", { exact: true }).fill("0");
  await page
    .getByRole("combobox", { name: "Product Condition", exact: true })
    .selectOption("NORMAL");
  await page
    .getByLabel(
      "All applicable costs are recorded, including explicit zero expenses",
    )
    .check();
  await page.getByRole("button", { name: "Review details", exact: true }).click();
  await page.getByRole("button", { name: "Confirm product", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Product added", exact: true }),
  ).toBeVisible();
  await page.getByRole("link", { name: "View Product", exact: true }).click();
  const id = page.url().split("/").pop()!;
  await page
    .getByRole("link", { name: "Get Advice", exact: true })
    .first()
    .click();
  await expect(page).toHaveURL(new RegExp("stock=" + id));
  await expect(
    page.getByRole("button", {
      name: "How should I care for this product?",
      exact: true,
    }),
  ).toBeVisible();
  await post(
    page,
    "/me/ai-settings",
    { apiKey: "synthetic-controlled-v4-test-key" },
    "PUT",
  );
  await page
    .getByRole("button", {
      name: "How should I care for this product?",
      exact: true,
    })
    .click();
  await expect(page.locator(".care-guide").first()).toContainText(
    /Controlled test suggestion|SYNTHETIC CONTROLLED/,
  );
  for (const quantity of ["1", "2"]) {
    await page.goto(state().web + "/sell?context=OWNED&stock=" + id);
    await expect(
      page.getByRole("heading", { name: "Enter selling information" }),
    ).toBeVisible();
    await expect(page.locator("#main select")).toHaveCount(0);
    await page
      .getByLabel("Quantity to sell (kg)", { exact: true })
      .fill(quantity);
    await page.getByLabel("Actual agreed price per kg (BDT)").fill("100");
    await page
      .getByLabel("I confirm there are no additional selling expenses")
      .check();
    await page
      .getByRole("button", { name: "Review Sale", exact: true })
      .click();
    await expect(
      page.getByRole("heading", { name: "Review and confirm" }),
    ).toBeVisible();
    await page
      .getByRole("button", { name: "Confirm Sale", exact: true })
      .click();
    await expect(
      page.getByRole("heading", { name: "Sale completed", exact: true }),
    ).toBeVisible();
  }
  const actual = await (
    await page.request.get(state().web + "/api/v1/v3/stocks/" + id)
  ).json();
  expect(actual.quantityKg).toBe("0.000");
  expect(actual.sales).toHaveLength(2);
  expect(actual.realizedProfitBdt).toBe("199.99");
  await page.goto(state().web + "/bills");
  await expect(
    page.getByRole("heading", { name: "My Accounts", exact: true }),
  ).toBeVisible();
  await page
    .locator(".page-tabs")
    .getByRole("button", { name: "Transactions", exact: true })
    .click();
  await expect(page.locator(".v4-ledger details").first()).toBeVisible();
  await page
    .locator(".page-tabs")
    .getByRole("button", { name: "Bills", exact: true })
    .click();
  await expect(
    page.getByText(
      "Payments are recorded by the warehouse team. This app does not accept online payments.",
    ),
  ).toBeVisible();
});
test("unknown optional information and collection requests never fabricate a sale", async ({
  page,
}) => {
  await login(page);
  const { product, location } = await prepare(page, false);
  await page.goto(state().web + "/add-products");
  await page.locator(".v7-picker-grid").getByRole("button", { name: product.name, exact: true }).click();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel("Quantity (kg)", { exact: true }).fill("1");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("radio", { name: location.name }).check();
  await page.getByRole("button", { name: "Review details", exact: true }).click();
  await page.getByRole("button", { name: "Confirm product", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Product added", exact: true }),
  ).toBeVisible();
  await page.getByRole("link", { name: "View Product", exact: true }).click();
  const unknownId = page.url().split("/").pop();
  const unknown = await (
    await page.request.get(state().web + "/api/v1/v3/stocks/" + unknownId)
  ).json();
  expect(unknown.acquisition_paisa).toBeNull();
  expect(unknown.costCompleteness).toBe("INCOMPLETE_EXPENSES");
  const batches = await (
    await page.request.get(
      state().web + "/api/v1/batches?status=ACTIVE&size=100",
    )
  ).json();
  const batch = batches.items.find(
    (b: any) => Number(b.remainingQuantityKg) > 1,
  );
  expect(batch).toBeTruthy();
  await page.goto(state().web + "/sell?context=BATCH&stock=" + batch.id);
  await expect(
    page.getByRole("heading", { name: "Collection and sale", exact: true }),
  ).toBeVisible();
  const collect = page
    .getByRole("button", { name: "Request collection", exact: true })
    .last();
  if (await collect.isVisible()) {
    await page.getByLabel("Quantity to sell (kg)", { exact: true }).fill("1");
    await collect.click();
    await expect(
      page.getByRole("heading", { name: "Collection requested", exact: true }),
    ).toBeVisible();
    await expect(
      page.getByRole("heading", { name: "Sale completed", exact: true }),
    ).toHaveCount(0);
  }
});
test("mobile market detail, five tabs, Bangla and warehouse business separation", async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await login(page);
  await expect(page.locator(".native-bottom a")).toHaveCount(4);
  await expect(page.locator(".native-bottom button")).toHaveCount(1);
  await page.goto(state().web + "/prices");
  await expect(page.locator(".v6-price-row").first()).toBeVisible();
  await expect(page.locator(".v6-price-row").first()).not.toContainText("SIMULATED");
  await expect(page.getByText("University showcase: some prices are illustrative. Check observation details before trading.")).toBeVisible();
  await page.locator(".v6-price-row").first().click();
  await expect(
    page.getByText(
      "Future prices are estimates, not promises. Missing information stays unavailable.",
    ),
  ).toBeVisible();
  await page.getByRole("button", { name: "বাংলা", exact: true }).click();
  await expect(page.locator(".native-bottom")).toContainText("হিসাব");
  await expect(
    page.getByRole("heading", { name: "বাজারদর", exact: true }),
  ).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth + 1,
    ),
  ).toBeTruthy();
  await page.screenshot({
    path: state().directory + "/v4-market-mobile.png",
    fullPage: true,
  });
  const context = await page.context().browser()!.newContext();
  const manager = await context.newPage();
  await login(manager, "Warehouse Owner & Manager");
  await expect(
    manager
      .getByRole("link", { name: "My Product Business", exact: true })
      .first(),
  ).toBeVisible();
  await manager
    .getByRole("link", { name: "My Warehouse Business", exact: true })
    .first()
    .click();
  await expect(
    manager.getByRole("link", { name: "Review Requests", exact: true }),
  ).toBeVisible();
  await expect(
    manager.getByRole("link", { name: "Record Expense", exact: true }),
  ).toBeVisible();
  await manager
    .getByRole("link", { name: "My Product Business", exact: true })
    .first()
    .click();
  await expect(
    manager.locator(".v7-quick-actions").getByRole("link", { name: /Sell Product/ }),
  ).toBeVisible();
  await context.close();
});

test("released-product sale uses its selected lot and never deducts warehouse stock again", async ({
  page,
}) => {
  await login(page);
  const releases = await (
    await page.request.get(state().web + "/api/v1/releases?size=100")
  ).json();
  const release = releases.find((r: any) => Number(r.eligibleUnsoldKg) > 1);
  expect(release).toBeTruthy();
  const before = await (
    await page.request.get(state().web + "/api/v1/batches/" + release.batch_id)
  ).json();
  await page.goto(
    state().web +
      "/sell?context=BATCH&stock=" +
      release.batch_id +
      "&release=" +
      release.id,
  );
  await expect(
    page.getByRole("heading", { name: "Enter selling information" }),
  ).toBeVisible();
  await page.getByLabel("Quantity to sell (kg)", { exact: true }).fill("1");
  await page.getByLabel("Actual agreed price per kg (BDT)").fill("100");
  await page
    .getByLabel("I confirm there are no additional selling expenses")
    .check();
  await page
    .getByLabel("Buyer name or reference", { exact: true })
    .fill("Isolated V4 buyer");
  await page.getByRole("button", { name: "Review Sale", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Review and confirm" }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Confirm Sale", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Sale completed", exact: true }),
  ).toBeVisible();
  const after = await (
    await page.request.get(state().web + "/api/v1/batches/" + release.batch_id)
  ).json();
  expect(after.remainingQuantityKg).toBe(before.remainingQuantityKg);
});
