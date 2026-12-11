import {
  test,
  expect,
  request as requestFactory,
  type Page,
} from "@playwright/test";
import {
  state,
  Client,
  uiLogin,
  action,
  openRow,
  closeRecord,
  day,
  seconds,
  activeFarmer,
  monitor,
} from "./helpers";
import fs from "node:fs";
import { execFileSync } from "node:child_process";
const by = (dialog: any, name: string) =>
  dialog.getByLabel(new RegExp("^" + name, "i"));
async function setupRoles(request: any) {
  const admin = new Client(await requestFactory.newContext());
  await admin.login(state().adminEmail);
  const manager = await admin.call(
    "POST",
    "/users",
    {
      email: `manager-${crypto.randomUUID()}@example.invalid`,
      password: state().password,
      displayName: "Synthetic manager",
      role: "WAREHOUSE_MANAGER",
    },
    201,
  );
  const staff = await admin.call(
    "POST",
    "/users",
    {
      email: `staff-${crypto.randomUUID()}@example.invalid`,
      password: state().password,
      displayName: "Synthetic staff",
      role: "WAREHOUSE_STAFF",
    },
    201,
  );
  return { admin, manager, staff };
}
test("complete agricultural storage, billing, market, advisor and sale workflow", async ({
  browser,
  request,
}) => {
  test.setTimeout(240000);
  const { admin, manager, staff } = await setupRoles(request);
  const adminContext = await browser.newContext();
  const adminPage = await adminContext.newPage();
  await uiLogin(adminPage, state().adminEmail);
  const unexpected: string[] = [];
  monitor(adminPage, unexpected);
  await adminPage.goto(state().web + "/categories");
  await action(adminPage, "Create categories", async (d) => {
    await by(d, "Name").fill("SYNTHETIC E2E crops");
    await by(d, "Description").fill(
      "Automated isolated fixture; not production data",
    );
  });
  const categories = await admin.call("GET", "/product-categories?size=100");
  const category = categories.items.find(
    (v: any) => v.name === "SYNTHETIC E2E crops",
  );
  expect(category).toBeTruthy();
  const product = await admin.call(
    "POST",
    "/products",
    {
      name: "SYNTHETIC E2E harvest",
      categoryId: category.id,
      measurementUnit: "KG",
      shelfLifeDays: 90,
      minimumCelsius: "0",
      maximumCelsius: "30",
      requiresAirflow: false,
      allowedStorageTypes: ["GENERAL"],
      active: true,
    },
    201,
  );
  const warehouse = await admin.call(
    "POST",
    "/warehouses",
    {
      operatorId: manager.id,
      name: "SYNTHETIC E2E warehouse",
      location: "Synthetic district",
      active: true,
    },
    201,
  );
  await admin.call(
    "POST",
    `/warehouses/${warehouse.id}/assignments`,
    { userId: staff.id },
    204,
  );
  const unit = await admin.call(
    "POST",
    "/storage-units",
    {
      code: "SYN-E2E",
      storageType: "GENERAL",
      capacityKg: "1000",
      warehouseId: warehouse.id,
      minimumCelsius: "0",
      maximumCelsius: "20",
      hasAirflow: false,
      active: true,
    },
    201,
  );
  const managerAPI = new Client(await requestFactory.newContext());
  await managerAPI.login(manager.email);
  const effective = new Date(Date.now() + 2000)
    .toISOString()
    .replace(/\.\d{3}Z$/, "Z");
  await managerAPI.call(
    "POST",
    `/storage-units/${unit.id}/rates`,
    {
      effectiveFrom: effective,
      period: "DAILY",
      baseRate: "100",
      energyRate: "0",
      ventilationRate: "0",
    },
    201,
  );
  await new Promise((r) => setTimeout(r, 2300));
  const farmerContext = await browser.newContext();
  const farmer = await farmerContext.newPage();
  monitor(farmer, unexpected);
  const email = `farmer-${crypto.randomUUID()}@example.invalid`;
  await farmer.goto(state().web + "/register");
  await farmer
    .getByLabel("Display name", { exact: true })
    .fill("Synthetic E2E farmer");
  await farmer.getByLabel("Email", { exact: true }).fill(email);
  await farmer.getByLabel("Password", { exact: true }).fill(state().password);
  await farmer.getByLabel("Phone", { exact: true }).fill("Synthetic only");
  await farmer.getByLabel("Address", { exact: true }).fill("Synthetic only");
  await farmer
    .getByRole("button", { name: "Create account", exact: true })
    .click();
  await expect(
    farmer.getByRole("heading", { name: "Account approval pending" }),
  ).toBeVisible();
  await adminPage.goto(state().web + "/users");
  await adminPage.getByLabel("Search", { exact: true }).fill(email);
  await adminPage.getByRole("button", { name: "Search", exact: true }).click();
  await openRow(adminPage, email);
  await action(adminPage, "Change account status", async (d) => {
    await by(d, "Status").selectOption("ACTIVE");
    await by(d, "Reason").fill("Synthetic E2E activation");
  });
  await closeRecord(adminPage);
  await uiLogin(farmer, email);
  await farmer.goto(state().web + "/requests");
  await action(farmer, "Create requests", async (d) => {
    await by(d, "Product id").selectOption(product.id);
    await by(d, "Warehouse id").selectOption(warehouse.id);
    await by(d, "Quantity kg").fill("100");
    await by(d, "Harvest on").fill(day());
    await by(d, "Notes").fill("Synthetic automated intake");
  });
  const farmerAPI = new Client(farmer.request);
  farmerAPI.token = (await farmerAPI.call("GET", "/auth/csrf")).token;
  const req = (await farmerAPI.call("GET", "/storage-requests?size=20"))
    .items[0];
  expect(req.status).toBe("SUBMITTED");
  const staffContext = await browser.newContext();
  const staffPage = await staffContext.newPage();
  monitor(staffPage, unexpected);
  await uiLogin(staffPage, staff.email);
  await staffPage.goto(state().web + "/requests");
  await openRow(staffPage, req.id);
  await action(staffPage, "Record inspection", async (d) => {
    await by(d, "Received kg").fill("100");
    await by(d, "Condition").selectOption("GOOD");
    await by(d, "Accepted").selectOption("true");
    await by(d, "Temperature celsius").fill("8");
    await by(d, "Notes").fill("Synthetic physical intake");
  });
  await closeRecord(staffPage);
  const managerContext = await browser.newContext();
  const managerPage = await managerContext.newPage();
  monitor(managerPage, unexpected);
  await uiLogin(managerPage, manager.email);
  await managerPage.goto(state().web + "/requests");
  await openRow(managerPage, req.id);
  await action(managerPage, "Approve or reject", async (d) => {
    await by(d, "Approve").selectOption("true");
    await by(d, "Reason").fill("Synthetic approval");
  });
  await closeRecord(managerPage);
  await staffPage.reload();
  await openRow(staffPage, req.id);
  await action(staffPage, "Record inspection", async (d) => {
    await by(d, "Received kg").fill("100");
    await by(d, "Condition").selectOption("GOOD");
    await by(d, "Accepted").selectOption("true");
    await by(d, "Temperature celsius").fill("8");
    await by(d, "Notes").fill("Synthetic receiving confirmation");
  });
  await action(staffPage, "Confirm deposit", async (d) => {
    await by(d, "Unit id").selectOption(unit.id);
    await by(d, "Accepted kg").fill("100");
    await by(d, "Initial cost bdt").fill("1000.01");
    const expiry = new Date(day() + "T00:00:00Z");
    expiry.setUTCDate(expiry.getUTCDate() + 60);
    await by(d, "Expires on").fill(expiry.toISOString().slice(0, 10));
  });
  await closeRecord(staffPage);
  const batch = (await farmerAPI.call("GET", "/batches?size=20")).items[0];
  expect(batch.remainingQuantityKg).toBe("100.000");
  expect(
    (await admin.call("GET", `/storage-units/${unit.id}`)).occupiedCapacityKg,
  ).toBe("100.000");
  await farmer.goto(state().web + "/inventory");
  await expect(
    farmer.getByRole("row").filter({ hasText: batch.id.slice(0, 8) }),
  ).toBeVisible();
  await staffPage.goto(state().web + `/quality?batch=${batch.id}`);
  await action(staffPage, "Record inspection", async (d) => {
    await by(d, "Condition").selectOption("GOOD");
    await by(d, "Temperature celsius").fill("8");
    await by(d, "Remaining shelf days").fill("60");
    await by(d, "Observed damaged kg").fill("0");
    const review = new Date(day() + "T00:00:00Z");
    review.setUTCDate(review.getUTCDate() + 50);
    await by(d, "Review on").fill(review.toISOString().slice(0, 10));
    await by(d, "Notes").fill("Synthetic ongoing quality");
  });
  await managerPage.goto(state().web + "/billing");
  await action(managerPage, "Run storage billing", async (d) => {
    await by(d, "Warehouse id").selectOption(warehouse.id);
    await by(d, "Cutoff").fill(
      await managerPage.evaluate(() => {
        const d = new Date();
        return new Date(d.getTime() - d.getTimezoneOffset() * 60000)
          .toISOString()
          .slice(0, 19);
      }),
    );
  });
  const invoice = (await managerAPI.call("GET", "/invoices?size=20"))[0];
  expect(Number(invoice.totalBdt)).toBeGreaterThan(0.01);
  await managerPage.goto(state().web + `/billing?record=${invoice.id}`);
  await action(managerPage, "Record payment", async (d) => {
    await by(d, "Amount bdt").fill("0.01");
    await by(d, "Receipt reference").fill(crypto.randomUUID());
  });
  const partialInvoice = await managerAPI.call(
    "GET",
    `/invoices/${invoice.id}`,
  );
  expect(partialInvoice.paymentState).toBe("PARTIALLY_PAID");
  await action(managerPage, "Record payment", async (d) => {
    await by(d, "Amount bdt").fill(partialInvoice.outstandingBdt);
    await by(d, "Receipt reference").fill(crypto.randomUUID());
  });
  expect(
    (await managerAPI.call("GET", `/invoices/${invoice.id}`)).outstandingBdt,
  ).toBe("0.00");
  await managerPage.emulateMedia({ media: "print" });
  await expect(managerPage.locator(".invoice-print")).toBeVisible();
  await managerPage.screenshot({
    path: state().dir + "/invoice.png",
    fullPage: true,
  });
  await managerPage.emulateMedia({ media: "screen" });
  await closeRecord(managerPage);
  const location = await admin.call("POST", "/markets", {
    name: "SYNTHETIC E2E market",
    location: "Synthetic",
    district: "Synthetic",
  });
  const headers =
    "productId,marketId,observedOn,priceBdt,unit,priceType,provenance,source,sourceReference,verified";
  const csv = [headers];
  for (let i = 0; i < 30; i++) {
    const date = new Date(day() + "T00:00:00Z");
    date.setUTCDate(date.getUTCDate() - (29 - i));
    csv.push(
      [
        product.id,
        location.id,
        date.toISOString().slice(0, 10),
        String(10 + i),
        "KG",
        "WHOLESALE",
        "ACTUAL",
        "SYNTHETIC E2E FIXTURE",
        "NOT REAL MARKET DATA",
        "true",
      ].join(","),
    );
  }
  await adminPage.goto(state().web + "/market");
  await adminPage.getByLabel("CSV file").setInputFiles({
    name: "synthetic.csv",
    mimeType: "text/csv",
    buffer: Buffer.from(csv.join("\n")),
  });
  await adminPage.getByLabel("I confirm the provenance").check();
  await adminPage
    .getByRole("button", { name: "Import observations", exact: true })
    .click();
  await expect(adminPage.locator(".compact strong").first()).toHaveText("30");
  const forecasts = [];
  for (const algorithm of [
    "SIMPLE_MOVING_AVERAGE",
    "WEIGHTED_MOVING_AVERAGE",
    "LINEAR_REGRESSION",
  ]) {
    forecasts.push(
      await farmerAPI.call("POST", "/forecasts", {
        productId: product.id,
        marketId: location.id,
        priceType: "WHOLESALE",
        provenance: "ACTUAL",
        cutoff: day(),
        horizonDays: 7,
        windowDays: 7,
        algorithm,
        maximumRatio: "4",
      }),
    );
  }
  expect(forecasts.map((f) => f.predictedPriceBdtPerKg)).toEqual([
    "36.000000",
    "37.000000",
    "46.000000",
  ]);
  // No owner-level handling fee is invented; applicable scenario expenses are explicit.
  const projection = await farmerAPI.call(
    "POST",
    `/batches/${batch.id}/profit-projection`,
    {
      forecastId: forecasts[2].id,
      transportBdt: "1",
      handlingBdt: "0",
      otherCostBdt: "0",
      maxQualityAgeHours: 24,
      maxMarketAgeDays: 1,
    },
  );
  expect(projection.status).toBe("CALCULATED_UNVERIFIED_PENDING_PHASE12");
  expect(projection.currentSale.revenueBdt).toBe("3900.00");
  expect(projection.futureSale.revenueBdt).toBe("4600.00");
  await farmer.goto(state().web + "/settings/ai");
  await farmer
    .getByLabel("Gemini API key", { exact: true })
    .fill("synthetic-e2e-personal-owner");
  await farmer
    .getByRole("button", { name: "Save Configuration", exact: true })
    .click();
  await expect(farmer.getByRole("status")).toContainText("Configuration saved");
  await farmer
    .getByRole("button", { name: "Test Connection", exact: true })
    .click();
  await expect(farmer.getByRole("status")).toHaveText("CONNECTED");
  await expect(farmer.locator('input[name="geminiApiKey"]')).toHaveValue("");
  await farmer.goto(state().web + "/advisor");
  const refs = farmer.locator(".reference");
  await refs.nth(0).getByLabel("Exact reference ID").fill(batch.id);
  await refs.nth(1).getByLabel("Exact reference ID").fill(location.id);
  await farmer.getByRole("checkbox").filter({ visible: true }).first().check();
  await action(farmer, "Generate recommendation", async (d) => {
    await by(d, "Transport bdt").fill("1");
    await by(d, "Handling bdt").fill("0");
    await by(d, "Other cost bdt").fill("0");
  });
  await expect(farmer.locator(".advice-card").first()).toContainText(
    /sell now/i,
  );
  await expect(farmer.locator(".advice-card").first()).toContainText("AI GENERATED");
  await expect(farmer.locator(".advice-card").first()).toContainText("PROVIDER OK");
  await expect(farmer.locator(".advice-card").first().getByText("CURRENT", { exact: true })).toBeVisible();
  await farmer.goto(state().web + "/withdrawals");
  await action(farmer, "Create withdrawals", async (d) => {
    await by(d, "Batch id").selectOption(batch.id);
    await by(d, "Quantity kg").fill("40");
  });
  let withdrawal = (await farmerAPI.call("GET", "/withdrawals?size=20"))[0];
  await managerAPI.call("POST", `/withdrawals/${withdrawal.id}/approve`);
  await staffPage.goto(state().web + "/withdrawals");
  await openRow(staffPage, withdrawal.id.slice(0, 8));
  await action(staffPage, "Release stock", async (d) => {
    await by(d, "Quantity kg").fill("40");
  });
  await closeRecord(staffPage);
  expect(
    (await farmerAPI.call("GET", `/batches/${batch.id}`)).remainingQuantityKg,
  ).toBe("60.000");
  let release = (await farmerAPI.call("GET", "/releases?size=20"))[0];
  await farmer.goto(state().web + "/releases");
  await openRow(farmer, release.id.slice(0, 8));
  await action(farmer, "Record sale", async (d) => {
    await by(d, "Quantity kg").fill("20");
    await by(d, "Revenue bdt").fill("800");
    await by(d, "Transport bdt").fill("1");
    await by(d, "Other cost bdt").fill("0");
    await by(d, "Buyer reference").fill("Synthetic buyer");
    await by(d, "Sold at").fill(
      await farmer.evaluate(() => {
        const d = new Date();
        return new Date(d.getTime() - d.getTimezoneOffset() * 60000)
          .toISOString()
          .slice(0, 19);
      }),
    );
  });
  await closeRecord(farmer);
  expect(
    (await farmerAPI.call("GET", `/batches/${batch.id}`)).remainingQuantityKg,
  ).toBe("60.000");
  expect(
    (await farmerAPI.call("GET", `/releases/${release.id}`)).eligibleUnsoldKg,
  ).toBe("20.000");
  withdrawal = await farmerAPI.call(
    "POST",
    "/withdrawals",
    { batchId: batch.id, quantityKg: "60" },
    201,
  );
  await managerAPI.call("POST", `/withdrawals/${withdrawal.id}/approve`);
  const staffAPI = new Client(staffPage.request);
  staffAPI.token = (await staffAPI.call("GET", "/auth/csrf")).token;
  const version = (await farmerAPI.call("GET", `/batches/${batch.id}`)).version;
  await staffAPI.call(
    "POST",
    `/withdrawals/${withdrawal.id}/release`,
    { quantityKg: "60" },
    200,
    { "If-Match": `"${version}"` },
  );
  expect(
    (await farmerAPI.call("GET", `/batches/${batch.id}`)).remainingQuantityKg,
  ).toBe("0.000");
  expect(
    (await admin.call("GET", `/storage-units/${unit.id}`)).occupiedCapacityKg,
  ).toBe("0.000");
  const remaining = (await farmerAPI.call("GET", "/releases?size=20")).find(
    (r: any) => r.quantityKg === "60.000",
  );
  for (const [r, qty, revenue] of [
    [release, "20", "800"],
    [remaining, "60", "2400"],
  ] as any[]) {
    await farmerAPI.call(
      "POST",
      "/sales",
      {
        releaseId: r.id,
        quantityKg: qty,
        revenueBdt: revenue,
        transportBdt: "0",
        otherCostBdt: "0",
        buyerReference: "Synthetic final buyer",
        soldAt: seconds(),
      },
      201,
    );
  }
  const summary = await farmerAPI.call("GET", "/sales-summary");
  expect(summary.soldKg).toBe("100.000");
  expect(summary.initialBdt).toBe("1000.01");
  expect(summary.revenueBdt).toBe("4000.00");
  expect(summary.costCompleteness).toBe("COMPLETE_RECORDED_COSTS");
  const paisa = (v: string) => BigInt(v.replace(".", ""));
  expect(paisa(summary.realizedProfitBdt)).toBe(
    paisa(summary.revenueBdt) -
      paisa(summary.initialBdt) -
      paisa(summary.storageBdt) -
      paisa(summary.transportBdt) -
      paisa(summary.otherBdt),
  );
  await farmer.goto(state().web + "/");
  await expect(farmer.locator(".chart").first()).toBeVisible();
  await expect(
    farmer
      .locator(".stat")
      .filter({ hasText: "Stored inventory" })
      .locator("strong"),
  ).toHaveText("0.000 kg");
  await expect(
    farmer
      .locator(".stat")
      .filter({ hasText: "Active storage batches" })
      .locator("strong"),
  ).toHaveText("0");
  await expect(farmer.locator(".recharts-pie-sector").first()).toBeVisible();
  await farmer.screenshot({
    path: state().dir + "/dashboard.png",
    fullPage: true,
  });
  expect(unexpected).toEqual([]);
  for (const c of [adminContext, farmerContext, staffContext, managerContext])
    await c.close();
});

test("personal AI settings, safe failures, CSRF, ownership and browser storage", async ({
  browser,
  request,
}) => {
  const admin = new Client(await requestFactory.newContext());
  await admin.login(state().adminEmail);
  const owner = await activeFarmer(admin, "settings");
  const context = await browser.newContext();
  const page = await context.newPage();
  const errors: string[] = [];
  monitor(page, errors);
  await uiLogin(page, owner.email);
  await page.goto(state().web + "/settings/ai");
  const input = page.getByLabel("Gemini API key", { exact: true });
  await input.fill("synthetic-browser-personal-key");
  await expect(input).toHaveAttribute("type", "password");
  await page.getByRole("button", { name: "Show API key" }).click();
  await expect(input).toHaveAttribute("type", "text");
  await page
    .getByRole("button", { name: "Save Configuration", exact: true })
    .click();
  await expect(page.getByRole("status")).toHaveText("Configuration saved");
  await expect(page.locator('input[name="geminiApiKey"]')).toHaveValue("");
  await page
    .getByRole("button", { name: "Test Connection", exact: true })
    .click();
  await expect(page.getByRole("status")).toHaveText("CONNECTED");
  const local = new Client(page.request);
  local.token = (await local.call("GET", "/auth/csrf")).token;
  const safe = await local.call("GET", "/me/ai-settings");
  expect(JSON.stringify(safe).includes("synthetic-browser-personal-key")).toBe(
    false,
  );
  expect(
    await page.evaluate(() =>
      JSON.stringify({ ...localStorage, ...sessionStorage }).includes(
        "synthetic-browser-personal-key",
      ),
    ),
  ).toBe(false);
  await page.reload();
  await expect(page.getByText("••••••••", { exact: true })).toBeVisible();
  await page
    .locator('input[name="geminiApiKey"]')
    .fill("synthetic-browser-invalid-key");
  await page
    .getByRole("button", { name: "Save Configuration", exact: true })
    .click();
  await expect(page.getByRole("status")).toHaveText("Configuration saved");
  await page
    .getByRole("button", { name: "Test Connection", exact: true })
    .click();
  await expect(page.getByRole("status")).toHaveText(
    "PROVIDER AUTHENTICATION FAILED",
  );
  await page
    .getByRole("button", { name: "Remove API Key", exact: true })
    .click();
  await page
    .getByRole("dialog")
    .getByRole("button", { name: "Confirm removal" })
    .click();
  await expect(page.getByRole("status")).toHaveText("Configuration removed");
  expect((await local.call("GET", "/me/ai-settings")).configured).toBe(false);
  await page.screenshot({
    path: state().dir + "/ai-settings.png",
    fullPage: true,
  });
  expect(errors).toEqual([]);
  await context.close();
});

test("mobile navigation, language/theme persistence, protected routes and session revocation", async ({
  browser,
  request,
}) => {
  const admin = new Client(await requestFactory.newContext());
  await admin.login(state().adminEmail);
  const owner = await activeFarmer(admin, "mobile");
  const context = await browser.newContext({
    viewport: { width: 390, height: 844 },
    isMobile: true,
  });
  const page = await context.newPage();
  const errors: string[] = [];
  monitor(page, errors);
  await uiLogin(page, owner.email);
  await page.getByRole("button", { name: "Open navigation" }).click();
  await expect(
    page
      .getByRole("navigation")
      .getByRole("link", { name: "Inventory", exact: true }),
  ).toBeVisible();
  await page
    .getByRole("navigation")
    .getByRole("link", { name: "Inventory", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Inventory", exact: true }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Toggle color theme" }).click();
  const theme = await page.locator("html").getAttribute("class");
  await page.reload();
  await expect(page.locator("html")).toHaveAttribute("class", theme || "");
  await page.getByRole("button", { name: "বাংলা", exact: true }).click();
  await page.getByRole("button", { name: "Open navigation" }).click();
  await expect(
    page
      .getByRole("navigation")
      .getByRole("link", { name: "মজুত", exact: true }),
  ).toBeVisible();
  await expect
    .poll(async () =>
      Math.round((await page.locator(".sidebar").boundingBox())!.x),
    )
    .toBe(0);
  await page.screenshot({ path: state().dir + "/mobile.png", fullPage: true });
  await page
    .getByRole("button", { name: "Close navigation" })
    .click({ position: { x: 380, y: 400 } });
  await page.goto(state().web + "/users");
  await expect(
    page.getByRole("heading", { name: "Access restricted" }),
  ).toBeVisible();
  await page.goto(state().web + "/");
  await admin.call("POST", `/users/${owner.id}/status`, {
    status: "SUSPENDED",
    reason: "Synthetic session revocation",
  });
  await page.reload();
  await expect(
    page.getByRole("heading", { name: /^(Sign in|প্রবেশ করুন)$/, exact: true }),
  ).toBeVisible();
  expect(errors).toEqual([]);
  await context.close();
});
