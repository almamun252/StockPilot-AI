import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
import { action, monitor } from "../e2e/helpers";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
async function login(page: Page, role: string) {
  await page.goto(state().web + "/login");
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page.locator(".sidebar")).toBeVisible();
  await page.waitForLoadState("networkidle");
}
async function selectProduct(page: Page) {
  const control = page.getByLabel("Product", { exact: true });
  await expect(control).toBeVisible();
  await expect(
    control.locator("option").filter({ hasText: /^Rice/ }),
  ).toHaveCount(1);
  await control.selectOption({
    label: (await control.locator("option").allTextContents()).find((s) =>
      s.startsWith("Rice"),
    )!,
  });
}
test("farmer home storage registration, controlled care, Java selling projection and partial sale", async ({
  browser,
}) => {
  test.setTimeout(180000);
  const s = state(),
    context = await browser.newContext(),
    page = await context.newPage();
  const failures: string[] = [];
  monitor(page, failures);
  await login(page, "Farmer");
  await page.goto(s.web + "/settings/ai");
  await page
    .getByLabel("Gemini API key", { exact: true })
    .fill("synthetic-controlled-v3-test-key");
  await page
    .getByRole("button", { name: "Save Configuration", exact: true })
    .click();
  await expect(page.getByRole("status")).toContainText("Configuration saved");
  await page.goto(s.web + "/storage-locations");
  await action(page, "Add storage location", async (dialog) => {
    await dialog
      .getByLabel("Storage name", { exact: false })
      .fill("Synthetic browser home");
    await dialog.getByLabel(/^Capacity/).fill("1000");
    await dialog.getByLabel(/^Known daily/).fill("2");
  });
  await page.goto(s.web + "/add-products");
  await selectProduct(page);
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel(/^Quantity/).fill("12");
  await page
    .getByLabel(/^Harvest or origin date/)
    .fill(new Date().toISOString().slice(0, 10));
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByLabel(/^My Storage Locations/)
    .selectOption({ label: "Synthetic browser home · UNKNOWN" });
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel(/^Acquisition or production/).fill("120.01");
  await page.getByLabel(/^Transport/).fill("0");
  await page.getByLabel(/^Handling/).fill("0");
  await page.getByLabel(/^All applicable acquisition/).selectOption("true");
  await page.getByLabel(/^Condition/).selectOption("NORMAL");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByLabel("Generate initial AI care guidance using my configured key")
    .check();
  await page
    .getByRole("button", { name: "Confirm product", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Your product is registered" }),
  ).toBeVisible();
  await expect(page.locator(".care-guide")).toContainText(
    "SYNTHETIC CONTROLLED TEST PROVIDER",
  );
  await page.getByRole("link", { name: "View product and next steps" }).click();
  await expect(
    page.getByRole("heading", { name: "Rice (Demo)", exact: true }),
  ).toBeVisible();
  const stock = page.url().split("/").pop();
  const market = page.getByLabel("Market", { exact: true }).first();
  await expect(
    market.locator("option").filter({ hasText: /^dhaka/i }),
  ).toHaveCount(1);
  await market.selectOption({
    label: (await market.locator("option").allTextContents()).find((s) =>
      s.toLowerCase().startsWith("dhaka"),
    )!,
  });
  await page
    .getByLabel("No additional selling expenses", { exact: true })
    .check();
  await page
    .getByRole("button", { name: "Compare selling now and later", exact: true })
    .click();
  await expect(page.locator(".projection-result")).toContainText("Sell today");
  await expect(page.locator(".projection-result")).toContainText("SIMULATED");
  await page.screenshot({
    path: s.directory + "/v3-product-detail.png",
    fullPage: true,
  });
  await action(page, "Record direct sale", async (dialog) => {
    await dialog.getByLabel(/^Quantity/).fill("2");
    await dialog.getByLabel(/^Actual selling/).fill("100");
    await dialog.getByLabel(/^Transport/).fill("0");
    await dialog.getByLabel(/^Handling/).fill("0");
    await dialog.getByLabel(/^Other/).fill("0");
  });
  await expect(page.locator(".stats-grid").first()).toContainText("10 kg");
  const actual = await (
    await page.request.get(s.web + "/api/v1/v3/stocks/" + stock)
  ).json();
  expect(actual.quantityKg).toBe("10.000");
  expect(actual.sales).toHaveLength(1);
  expect(actual.sales[0].profitBdt).toBe("180.00");
  await page.getByRole("button", { name: "বাংলা", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "পণ্যের পরিচর্যার সহায়ক", exact: true }),
  ).toBeVisible();
  expect(failures).toEqual([]);
  await context.close();
});
test("warehouse owner switches business areas, records a paid expense, keeps customer workflows and mobile usability", async ({
  browser,
}) => {
  const s = state(),
    context = await browser.newContext({
      viewport: { width: 390, height: 844 },
      isMobile: true,
    }),
    page = await context.newPage();
  const failures: string[] = [];
  monitor(page, failures);
  await login(page, "Warehouse Manager");
  await expect(
    page.getByRole("heading", { name: "Your two business areas" }),
  ).toBeVisible();
  await page
    .getByRole("link", { name: "Warehouse Business", exact: true })
    .first()
    .click();
  await expect(
    page.getByRole("heading", { name: "Warehouse Business", exact: true }),
  ).toBeVisible();
  await expect(
    page.getByRole("heading", { name: "Recorded warehouse cash result" }),
  ).toBeVisible();
  await action(page, "Record warehouse operating expense", async (dialog) => {
    await dialog.getByLabel(/^Category/).selectOption("MAINTENANCE");
    await dialog.getByLabel(/^Amount/).fill("25.50");
  });
  await expect(
    page.getByRole("heading", { name: "Capacity and utilization" }),
  ).toBeVisible();
  await action(page, "Add owned warehouse storage unit", async (dialog) => {
    await dialog.getByLabel(/^Code/).fill("SYNTHETIC-BROWSER-UNIT");
    await dialog.getByLabel(/^Storage type/i).selectOption("GENERAL");
    await dialog.getByLabel(/^Capacity/).fill("25");
    await dialog.getByLabel(/^Minimum/).fill("0");
    await dialog.getByLabel(/^Maximum/).fill("20");
    await dialog.getByLabel(/^Has airflow/i).selectOption("false");
  });
  await page.getByText("Edit active storage units", { exact: true }).click();
  await action(page, "Edit SYNTHETIC-BROWSER-UNIT", async (dialog) => {
    await dialog.getByLabel(/^Capacity/).fill("30");
  });
  await expect(
    page.getByRole("row").filter({ hasText: "SYNTHETIC-BROWSER-UNIT" }),
  ).toContainText("30");
  await page.screenshot({
    path: s.directory + "/v3-owner-business-mobile.png",
    fullPage: true,
  });
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
  await page
    .getByRole("link", { name: "My Product Business", exact: true })
    .first()
    .click();
  await expect(page.locator(".owned-stock-card")).toHaveCount(1);
  await page.goto(s.web + "/requests?status=SUBMITTED");
  await expect(page.locator(".table-scroll").first()).toBeVisible();
  expect(failures).toEqual([]);
  await context.close();
});
