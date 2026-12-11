import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
import { action, closeRecord } from "../e2e/helpers";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
const ref = (id: string) => "SP-" + id.slice(-6).toUpperCase();
async function enter(page: Page, role: string) {
  await page.goto(state().web + "/login");
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page.locator(".sidebar")).toBeVisible();
  await page.waitForLoadState("networkidle");
}
async function openRequest(page: Page, id: string) {
  await page.goto(state().web + "/requests?status=SUBMITTED");
  const row = page.getByRole("row").filter({ hasText: ref(id) });
  await row.getByRole("button", { name: /View Details/ }).click();
}
test("farmer storage wizard, staff inspection, manager approval and customer next steps", async ({
  browser,
}) => {
  test.setTimeout(180000);
  const s = state();
  const farmerContext = await browser.newContext();
  const farmer = await farmerContext.newPage();
  const errors: string[] = [];
  farmer.on("pageerror", (e) => errors.push(e.message));
  await farmer.goto(s.web + "/login");
  await expect(
    farmer.getByRole("heading", { name: "Quick Demo Access" }),
  ).toBeVisible();
  await farmer.screenshot({ path: s.directory + "/v2-login.png" });
  await farmer.getByRole("button", { name: /^Farmer/ }).click();
  await expect(
    farmer.getByRole("heading", { name: "What would you like to do today?" }),
  ).toBeVisible();
  await expect(farmer.locator("html")).not.toHaveClass(/dark/);
  await farmer.waitForLoadState("networkidle");
  await farmer.screenshot({ path: s.directory + "/v2-farmer-home.png" });
  const before = (
    await (
      await farmer.request.get(s.web + "/api/v1/storage-requests?size=1")
    ).json()
  ).total;
  await farmer
    .locator(".goal-card")
    .filter({ hasText: "Store Products" })
    .click();
  await expect(
    farmer.getByRole("heading", {
      name: "What product would you like to store?",
    }),
  ).toBeVisible();
  await farmer.getByLabel("Search products").fill("Rice");
  await farmer.getByRole("radio", { name: /Rice/ }).first().check();
  await farmer.screenshot({ path: s.directory + "/v2-store-wizard.png" });
  await farmer.getByRole("button", { name: "Continue", exact: true }).click();
  await farmer.getByLabel("Quantity in kilograms").fill("125.5");
  await farmer.getByRole("button", { name: "Continue", exact: true }).click();
  await farmer.getByRole("radio", { name: /Tangail Harvest Hub/ }).check();
  await farmer.getByRole("button", { name: "Continue", exact: true }).click();
  await expect(farmer.locator(".review-list")).toContainText("125.5 kg");
  await expect(farmer.locator(".review-list")).toContainText(
    "Available after allocation",
  );
  expect(await farmer.locator(".storage-wizard").innerText()).not.toMatch(
    /[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9-]{23}/i,
  );
  const submitted = farmer.waitForResponse(
    (r) =>
      r.request().method() === "POST" &&
      r.url().endsWith("/api/v1/storage-requests"),
  );
  await farmer
    .getByRole("button", { name: "Submit storage request", exact: true })
    .click();
  const response = await submitted;
  expect(response.status()).toBe(201);
  const record = await response.json();
  await expect(
    farmer.getByRole("heading", {
      name: "Your storage request has been submitted",
    }),
  ).toBeVisible();
  expect(
    (
      await (
        await farmer.request.get(s.web + "/api/v1/storage-requests?size=1")
      ).json()
    ).total,
  ).toBe(before + 1);
  await farmer
    .getByRole("link", { name: "View My Request", exact: true })
    .click();
  await expect(farmer.locator(".next-step")).toContainText(
    "warehouse team needs to inspect",
  );
  const staffContext = await browser.newContext();
  const staff = await staffContext.newPage();
  staff.on("pageerror", (e) => errors.push(e.message));
  await enter(staff, "Warehouse Staff");
  await expect(
    staff.getByRole("heading", { name: "Your physical work today" }),
  ).toBeVisible();
  await openRequest(staff, record.id);
  await action(staff, "Inspect Products", async (d) => {
    await d.getByLabel(/^Received/).fill("125.5");
    await d.getByLabel(/^Condition/).selectOption("GOOD");
    await d.getByLabel(/^Accepted/).selectOption("true");
    await d.getByLabel(/^Temperature/).fill("8");
    await d.getByLabel(/^Notes/).fill("Synthetic V2 browser inspection");
  });
  const managerContext = await browser.newContext();
  const manager = await managerContext.newPage();
  manager.on("pageerror", (e) => errors.push(e.message));
  await enter(manager, "Warehouse Manager");
  await expect(
    manager.getByRole("heading", { name: "Today’s Tasks" }),
  ).toBeVisible();
  await manager.screenshot({ path: s.directory + "/v2-manager-home.png" });
  await openRequest(manager, record.id);
  await action(manager, "Review request", async (d) => {
    await d.getByLabel(/^Approve/).selectOption("true");
    await d
      .getByLabel(/^Reason/)
      .fill("Synthetic V2 approved after physical inspection");
  });
  await closeRecord(manager);
  await manager
    .getByRole("navigation")
    .getByRole("link", { name: "Receive & Store", exact: true })
    .click();
  await expect(
    manager
      .locator("select")
      .filter({ has: manager.locator('option[value="APPROVED"]') })
      .first(),
  ).toHaveValue("APPROVED");
  await farmer.reload();
  await expect(farmer.locator(".next-step")).toContainText(
    "Approved. Arrange delivery",
  );
  await farmer.getByRole("button", { name: "বাংলা", exact: true }).click();
  await expect(
    farmer.getByRole("heading", { name: "আমার আবেদন", exact: true }),
  ).toBeVisible();
  await expect(farmer.locator(".next-step")).toContainText("অনুমোদিত হয়েছে");
  await farmer.getByRole("button", { name: "EN", exact: true }).click();
  await farmer.goto(s.web + "/my-products");
  await expect(farmer.locator(".product-card").first()).toBeVisible();
  await expect(farmer.locator(".product-grid")).not.toContainText("Loading");
  await expect(farmer.locator(".product-grid")).not.toContainText(
    "Record unavailable",
  );
  await farmer.screenshot({ path: s.directory + "/v2-my-products.png" });
  await farmer
    .locator(".product-card")
    .first()
    .getByRole("link", { name: "Request Collection", exact: true })
    .click();
  await expect(
    farmer.getByRole("heading", { name: "Sell or Collect Products" }),
  ).toBeVisible();
  await farmer.getByLabel("Quantity to collect (kg)").fill("5");
  const withdraw = farmer.waitForResponse(
    (r) =>
      r.request().method() === "POST" &&
      r.url().endsWith("/api/v1/withdrawals"),
  );
  await farmer
    .getByRole("button", { name: "Request collection approval", exact: true })
    .click();
  expect((await withdraw).status()).toBe(201);
  await expect(
    farmer.getByRole("heading", {
      name: "Your collection request has been submitted",
    }),
  ).toBeVisible();
  await farmer.goto(s.web + "/advice");
  await expect(
    farmer.getByRole("heading", { name: "When should I sell my products?" }),
  ).toBeVisible();
  await farmer
    .getByLabel("No additional selling expenses", { exact: true })
    .check();
  await farmer
    .getByRole("button", { name: "Get selling advice", exact: true })
    .click();
  await expect(farmer.locator(".plain-advice")).toBeVisible();
  await expect(farmer.locator(".plain-advice")).toContainText(
    /Consider waiting|Consider selling now/,
  );
  await farmer.screenshot({ path: s.directory + "/v2-smart-advice.png" });
  await farmer.goto(s.web + "/settings/ai");
  await expect(
    farmer.getByLabel("Gemini API key", { exact: true }),
  ).toBeVisible();
  await farmer.goto(s.web + "/bills");
  await expect(
    farmer.getByRole("heading", { name: "Bills & Profit", exact: true }),
  ).toBeVisible();
  await expect(farmer.locator(".table-scroll").first()).toBeVisible();
  await farmer.goto(s.web + "/profile");
  await expect(
    farmer.getByRole("heading", { name: "Profile", exact: true }),
  ).toBeVisible();
  expect(errors).toEqual([]);
  for (const context of [farmerContext, staffContext, managerContext])
    await context.close();
});
test("admin and trader workspaces, market data, Bangla mobile navigation and neutral dark mode", async ({
  browser,
}) => {
  test.setTimeout(120000);
  const s = state();
  const adminContext = await browser.newContext();
  const admin = await adminContext.newPage();
  await enter(admin, "Administrator");
  await expect(
    admin.getByRole("heading", { name: "System Overview", exact: true }),
  ).toBeVisible();
  await admin.screenshot({ path: s.directory + "/v2-admin-home.png" });
  await adminContext.close();
  const traderContext = await browser.newContext();
  const trader = await traderContext.newPage();
  await enter(trader, "Trader");
  await expect(
    trader.getByRole("heading", { name: "Your business, at a glance" }),
  ).toBeVisible();
  await trader.goto(s.web + "/prices");
  await expect(trader.locator(".market-summary")).toBeVisible();
  await expect(trader.locator(".market-summary")).toContainText("SIMULATED");
  await expect(trader.locator(".chart")).toBeVisible();
  await expect(trader.locator(".price-direction")).not.toContainText(
    "Not enough market data",
  );
  await expect(trader.locator(".market-summary")).not.toContainText(
    "Unavailable",
  );
  await traderContext.close();
  const mobile = await browser.newContext({
    viewport: { width: 390, height: 844 },
    isMobile: true,
  });
  const page = await mobile.newPage();
  await page.goto(s.web + "/login");
  await page.evaluate(() => localStorage.setItem("stockpilot.theme", "dark"));
  await page.getByRole("button", { name: /^Farmer/ }).click();
  await expect(
    page.getByRole("heading", { name: "What would you like to do today?" }),
  ).toBeVisible();
  await expect(page.locator("html")).not.toHaveClass(/dark/);
  await page.getByRole("button", { name: "বাংলা", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "আজ আপনি কী করতে চান?" }),
  ).toBeVisible();
  await expect(page.getByRole("link", { name: /বাজারদর দেখুন/ })).toBeVisible();
  await expect(
    page.getByRole("link", { name: /বিক্রির পরামর্শ নিন/ }),
  ).toBeVisible();
  await page.screenshot({ path: s.directory + "/v2-mobile-home.png" });
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
  await page
    .getByRole("button", { name: "Open navigation", exact: true })
    .click();
  await page
    .getByRole("navigation")
    .getByRole("link", { name: "পণ্য জমা দিন", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "কোন পণ্য জমা দিতে চান?" }),
  ).toBeVisible();
  await page.getByRole("radio", { name: /Rice/ }).check();
  await page.getByRole("button", { name: "পরের ধাপ", exact: true }).click();
  const quantity = page.locator('input[type="number"]').first();
  await quantity.fill("");
  await page.getByRole("button", { name: "পরের ধাপ", exact: true }).click();
  expect(
    await quantity.evaluate(
      (element: HTMLInputElement) => element.validationMessage,
    ),
  ).toBe("এই ঘরটি পূরণ করুন।");
  await page.getByRole("button", { name: "Toggle color theme" }).click();
  await expect(page.locator("html")).toHaveClass(/dark/);
  const color = await page.evaluate(
    () => getComputedStyle(document.body).backgroundColor,
  );
  expect(color).toBe("rgb(16, 20, 24)");
  await page.reload();
  await expect(page.locator("html")).toHaveClass(/dark/);
  await mobile.close();
});
