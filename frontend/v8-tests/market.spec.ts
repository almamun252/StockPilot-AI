import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
const base = () =>
  JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8")).web as string;
async function get(page: Page, path: string) {
  const r = await page.request.get(base() + "/api/v1" + path);
  expect(r.ok(), await r.text()).toBeTruthy();
  return r.json();
}
async function login(page: Page, role: string) {
  await page.goto(base() + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page).toHaveURL(base() + "/");
}
async function capture(page: Page, name: string) {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth + 1,
    ),
  ).toBeTruthy();
  await page.screenshot({
    path: ".e2e/v8-results/" + name + ".png",
    animations: "disabled",
  });
}
test("market dashboard, catalog, authorized bulk reporting, drafts and correction review", async ({
  page,
  browser,
}) => {
  await login(page, "Market Administrator");
  await expect(page.locator(".market-progress")).toContainText("0 / 24");
  await capture(page, "dashboard");
  const nav = page.getByRole("navigation", { name: "Main navigation" });
  await nav.getByRole("link", { name: "Markets", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Markets", exact: true }),
  ).toBeVisible();
  await page.getByRole("searchbox", { name: "Search markets" }).fill("ঢাকা");
  await expect(page.locator(".market-list")).toContainText("Dhaka");
  await page.getByRole("searchbox", { name: "Search markets" }).clear();
  await capture(page, "markets");
  await page.getByRole("link", { name: "Add Market", exact: true }).click();
  for (const [label, value] of [
    ["Market name in Bangla", "পরীক্ষার বাজার"],
    ["Market name in English", "V8 Test Market"],
    ["Region in Bangla", "ঢাকা"],
    ["Region in English", "Dhaka"],
  ])
    await page.getByLabel(label, { exact: true }).fill(value);
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await expect(page).toHaveURL(base() + "/markets/manage");
  const market = (await get(page, "/v5/catalog/markets?q=V8%20Test%20Market"))
    .items[0];
  await page.goto(base() + "/markets/manage/" + market.id + "/edit");
  await page.getByLabel("Market name in English").fill("V8 Edited Market");
  await page.getByRole("button", { name: "Save", exact: true }).click();
  await expect(page).toHaveURL(base() + "/markets/manage");
  expect(
    (await get(page, "/v5/catalog/markets?q=V8%20Edited%20Market")).items[0].id,
  ).toBe(market.id);
  await page.goto(base() + "/market-representatives");
  await expect(
    page.getByText("No representatives yet", { exact: true }),
  ).toBeVisible();
  await capture(page, "representatives");
  await page.getByRole("link", { name: "Add Representative" }).click();
  await page.getByLabel("Full name").fill("Fixture Reporter");
  await page
    .getByLabel("Email", { exact: true })
    .fill("fixture-v8@example.test");
  await page.getByLabel("Password", { exact: true }).fill("FixturePassword84");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByRole("searchbox", { name: "Search markets" })
    .fill("V8 Edited");
  await page.getByRole("checkbox", { name: /V8 Edited/ }).check();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("button", { name: "Confirm creation" }).click();
  await expect(page.getByRole("status")).toContainText(
    "Representative created and assigned",
  );
  const ctx = await browser.newContext({
      viewport: { width: 390, height: 844 },
    }),
    rep = await ctx.newPage();
  await rep.goto(base() + "/login");
  await rep
    .getByLabel("Email", { exact: true })
    .fill("fixture-v8@example.test");
  await rep.locator("input[name=password]").fill("FixturePassword84");
  await rep.getByRole("button", { name: "Sign in", exact: true }).click();
  await expect(rep).toHaveURL(base() + "/");
  await rep.goto(base() + "/update-prices?market=" + market.id);
  await rep.locator(".market-context-picker summary").click();
  await expect(
    rep
      .getByRole("combobox", { name: "Market", exact: true })
      .locator("option"),
  ).toHaveCount(2);
  await rep.locator(".market-context-picker summary").click();
  await rep.getByRole("searchbox", { name: "Search products" }).fill("আলু");
  await rep
    .getByRole("textbox", { name: "Potato Wholesale", exact: true })
    .fill("৪০");
  await rep
    .getByRole("textbox", { name: "Potato Retail", exact: true })
    .fill("20");
  await rep.getByRole("searchbox", { name: "Search products" }).fill("Onion");
  await rep.getByRole("searchbox", { name: "Search products" }).fill("Potato");
  await expect(
    rep.getByRole("textbox", { name: "Potato Wholesale", exact: true }),
  ).toHaveValue("40");
  await rep.getByLabel("Common source").fill("Fixture direct observation");
  await rep.setViewportSize({ width: 390, height: 490 });
  const bar = await rep.locator(".market-sticky").boundingBox();
  expect(bar && bar.y + bar.height <= 490).toBeTruthy();
  await rep.setViewportSize({ width: 390, height: 844 });
  await capture(rep, "bulk-prices");
  await rep.getByRole("button", { name: "Save Draft", exact: true }).click();
  await expect(rep.getByRole("status")).toContainText("2");
  await rep.goto(base() + "/market-history?tab=drafts");
  await expect(rep.locator(".market-list .market-row")).toHaveCount(1);
  await capture(rep, "history");
  await rep.locator(".market-list .market-row").click();
  await rep
    .getByRole("link", { name: "Load draft", exact: true })
    .first()
    .click();
  await expect(
    rep.getByRole("textbox", { name: "Potato Wholesale", exact: true }),
  ).toHaveValue(/40/);
  await rep.getByRole("button", { name: "Review Prices", exact: true }).click();
  await expect(
    rep.getByRole("button", { name: "Confirm Submission", exact: true }),
  ).toBeDisabled();
  await expect(
    rep
      .locator(".market-review-row")
      .filter({ hasText: /acknowledge the anomaly/i }),
  ).toHaveCount(1);
  await capture(rep, "review");
  expect(
    (await get(rep, "/v5/report-page")).every((r: any) => r.state === "DRAFT"),
  ).toBeTruthy();
  await rep.getByRole("button", { name: "Back to Edit", exact: true }).click();
  await rep
    .getByRole("textbox", { name: "Potato Retail", exact: true })
    .fill("50");
  await rep.getByRole("button", { name: "Review Prices", exact: true }).click();
  await rep
    .getByRole("button", { name: "Confirm Submission", exact: true })
    .click();
  await expect(
    rep.getByRole("heading", { name: "Report Result" }),
  ).toBeVisible();
  const reports = await get(rep, "/v5/report-page");
  expect(
    reports.every(
      (r: any) =>
        r.state === "PUBLISHED" &&
        r.source_note === "Fixture direct observation",
    ),
  ).toBeTruthy();
  await rep.goto(base() + "/update-prices?market=" + market.id);
  await rep
    .getByRole("textbox", { name: "Potato Wholesale", exact: true })
    .fill("41");
  await rep.getByRole("button", { name: "Review Prices", exact: true }).click();
  await rep
    .getByRole("button", { name: "Confirm Submission", exact: true })
    .click();
  await expect(
    rep.getByRole("heading", { name: "Report Result" }),
  ).toBeVisible();
  await page.goto(base() + "/market-corrections");
  await page.locator(".market-list .market-row").first().click();
  await expect(page.getByText(/Original price.*40/)).toBeVisible();
  await page.getByLabel("Review reason").fill("Fixture verified observation");
  await page.getByRole("button", { name: "VERIFY", exact: true }).click();
  await expect(page.locator(".market-review-row")).toContainText(
    "Administrator reviewed",
  );
  await page.goto(base() + "/");
  await page.getByRole("button", { name: "More", exact: true }).click();
  await page.locator(".v7-language").click();
  await page.keyboard.press("Escape");
  await expect(page.locator(".market-progress")).toContainText(
    "আজকের বাজার হালনাগাদ",
  );
  await capture(page, "dashboard-bangla");
  await ctx.close();
});
