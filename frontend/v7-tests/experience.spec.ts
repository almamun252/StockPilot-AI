import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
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
async function login(page: Page, role = "Farmer") {
  await page.goto(state().web + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page).toHaveURL(state().web + "/");
}
async function noOverflow(page: Page) {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth + 1,
    ),
  ).toBeTruthy();
}
test("compact bilingual picker, actual recents, three-step unknown-cost registration and Java sale", async ({
  page,
}) => {
  await login(page);
  await expect(page.locator(".v7-overview")).toBeVisible();
  await expect(page.locator(".v7-quick-actions a")).toHaveCount(4);
  await expect(page.locator(".topbar .language-chip")).toBeHidden();
  await noOverflow(page);
  await page.screenshot({ path: ".e2e/v7-results/home.png", fullPage: true });
  await page.goto(state().web + "/my-products");
  await expect(page.locator("main a[href='/add-products']")).toHaveCount(1);
  await expect(
    page.getByRole("heading", { name: "No products found", exact: true }),
  ).toBeVisible();
  await page.screenshot({
    path: ".e2e/v7-results/my-products.png",
    fullPage: true,
  });
  const products = await get(page, "/v5/catalog/products?size=100");
  expect(products.items).toHaveLength(30);
  expect(products.items.every((p: any) => p.catalogKey)).toBeTruthy();
  const location = await post(page, "/v3/locations", {
    name: "Focused test storage",
    storageType: "HOME",
    environment: "UNKNOWN",
    ventilation: "UNKNOWN",
    active: true,
  });
  await page.goto(state().web + "/add-products");
  await expect(page.locator(".v7-picker-grid button")).toHaveCount(30);
  await expect(
    page.getByRole("button", { name: "Continue", exact: true }),
  ).toBeDisabled();
  await expect(page.locator(".v7-recents")).toHaveCount(0);
  await page.waitForFunction(
    () =>
      [...document.querySelectorAll<HTMLImageElement>(".v7-picker-grid img")]
        .length === 30 &&
      [
        ...document.querySelectorAll<HTMLImageElement>(".v7-picker-grid img"),
      ].every((i) => i.complete && i.naturalWidth > 0),
  );
  expect(
    await page
      .locator(".v7-picker-grid img")
      .evaluateAll((images) =>
        images.every((i) =>
          (i as HTMLImageElement).src.startsWith(
            location.origin + "/images/products/",
          ),
        ),
      ),
  ).toBeTruthy();
  await page
    .locator(".v7-chips button")
    .filter({ hasText: /^Spices$/ })
    .click();
  expect(await page.locator(".v7-picker-grid button").count()).toBeLessThan(30);
  await page.locator(".v7-chips button").filter({ hasText: /^All$/ }).click();
  await page
    .getByLabel("Search products", { exact: true })
    .fill("no matching crop");
  await expect(page.locator(".v7-picker-grid button")).toHaveCount(0);
  await page.getByRole("button", { name: "Reset filters" }).click();
  await page.getByRole("button", { name: "More", exact: true }).click();
  await page.locator(".v7-language").click();
  await page.keyboard.press("Escape");
  await page.getByLabel("পণ্যের নাম লিখুন", { exact: true }).fill("আলু");
  await page
    .locator(".v7-picker-grid button")
    .filter({ hasText: /^আলু$/ })
    .click();
  await expect(page.locator(".v7-wizard-actions")).toContainText("আলু");
  await noOverflow(page);
  await page.getByRole("button", { name: "আরও", exact: true }).click();
  await page.locator(".v7-language").click();
  await page.keyboard.press("Escape");
  await page.screenshot({
    path: ".e2e/v7-results/product-selection.png",
    animations: "disabled",
  });
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel("Quantity (kg)", { exact: true }).fill("1.234");
  await page.getByRole("radio", { name: "No, the complete cost is not known yet.", exact: true }).check();
  await expect(
    page.getByLabel("Acquisition or production cost (BDT)", { exact: true }),
  ).toHaveValue("");
  await page.screenshot({
    path: ".e2e/v7-results/product-registration.png",
    animations: "disabled",
  });
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("radio", { name: location.name, exact: true }).check();
  await page
    .getByRole("button", { name: "Review details", exact: true })
    .click();
  await expect(page.locator(".v7-review")).toContainText("Cost unknown");
  expect(await get(page, "/v3/stocks")).toHaveLength(0);
  await page
    .getByRole("button", { name: "Confirm product", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Product added", exact: true }),
  ).toBeVisible();
  const stocks = await get(page, "/v3/stocks");
  expect(stocks).toHaveLength(1);
  const stock = stocks[0];
  expect(stock.acquisition_paisa).toBeNull();
  expect(String(stock.remaining_grams)).toBe("1234");
  await page.goto(state().web + "/add-products");
  await expect(page.locator(".v7-recents button")).toHaveCount(1);
  await expect(page.locator(".v7-recents")).toContainText("Potato");
  await page.goto(state().web + "/sell?stock=" + stock.id + "&context=OWNED");
  await page.getByLabel("Quantity to sell (kg)", { exact: true }).fill("0.234");
  await page
    .getByLabel("Actual agreed price per kg (BDT)", { exact: true })
    .fill("40");
  await page.getByRole("button", { name: "Review Sale", exact: true }).click();
  await expect(
    page.getByText("Some costs are unknown. Complete profit cannot be shown.", {
      exact: true,
    }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Confirm Sale", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Sale completed", exact: true }),
  ).toBeVisible();
  const detail = await get(page, "/v3/stocks/" + stock.id);
  expect(String(detail.remaining_grams)).toBe("1000");
  expect(detail.realizedProfitBdt).toBeNull();
  await page.goto(state().web + "/prices");
  await expect(page.locator(".v6-price-row")).toHaveCount(30);
  await expect(page.getByRole("combobox", { name: "Data source" })).toHaveCount(
    0,
  );
  await noOverflow(page);
  await page.screenshot({
    path: ".e2e/v7-results/market-prices.png",
    fullPage: true,
  });
});
test("role-specific mobile and desktop navigation keeps settings reachable", async ({
  browser,
}) => {
  for (const role of [
    "Administrator",
    "Market Administrator",
    "Warehouse Owner & Manager",
    "Warehouse Staff",
  ]) {
    const ctx = await browser.newContext({
      viewport: { width: 390, height: 844 },
    });
    const page = await ctx.newPage();
    await login(page, role);
    await expect(page.locator(".v7-mobile-brand")).toBeVisible();
    await expect(page.locator(".topbar .mobile-toggle")).toBeHidden();
    await page.getByRole("button", { name: "More", exact: true }).click();
    await expect(page.locator(".v7-settings-panel")).toBeVisible();
    await page
      .locator(".v7-settings-panel button")
      .filter({ hasText: "Dark theme" })
      .click();
    await expect(page.locator("html")).toHaveClass(/dark/);
    await page.keyboard.press("Escape");
    await noOverflow(page);
    await page.setViewportSize({ width: 1440, height: 1000 });
    await expect(page.locator(".sidebar")).toBeVisible();
    await ctx.close();
  }
});
