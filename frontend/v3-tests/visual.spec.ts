import { test, expect } from "@playwright/test";
import fs from "node:fs";
import { monitor } from "../e2e/helpers";
test("visual corrections: currency per kg, route title and readable mobile summaries", async ({
  browser,
}) => {
  const s = JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
  const context = await browser.newContext();
  const page = await context.newPage();
  const failures: string[] = [];
  monitor(page, failures);
  await page.goto(s.web + "/login");
  await page.getByRole("button", { name: /^Farmer/ }).click();
  await expect(page.locator(".sidebar")).toBeVisible();
  await page.goto(s.web + "/my-stock");
  await page
    .locator(".owned-stock-card")
    .first()
    .getByRole("link", { name: "Care, markets & selling", exact: true })
    .click();
  await expect(page.locator(".breadcrumbs")).toContainText("My Products");
  const market = page.getByLabel("Market", { exact: true }).first();
  await expect(
    market.locator("option").filter({ hasText: /^dhaka/i }),
  ).toHaveCount(1);
  const label = (await market.locator("option").allTextContents()).find((s) =>
    /^dhaka/i.test(s),
  )!;
  await market.selectOption({ label });
  await page
    .getByLabel("No additional selling expenses", { exact: true })
    .check();
  await page
    .getByRole("button", { name: "Compare selling now and later", exact: true })
    .click();
  await expect(
    page.locator(".projection-result .details").first(),
  ).toContainText("৳");
  await expect(
    page.locator(".projection-result .details").first(),
  ).toContainText("/ kg");
  await page.screenshot({ path: s.directory + "/v3-verified-product.png" });
  expect(failures).toEqual([]);
  await context.close();
  const mobile = await browser.newContext({
    viewport: { width: 390, height: 844 },
    isMobile: true,
  });
  const owner = await mobile.newPage();
  await owner.goto(s.web + "/login");
  await owner.getByRole("button", { name: /^Warehouse Manager/ }).click();
  await expect(owner.locator(".sidebar")).toBeAttached();
  await owner.goto(s.web + "/warehouse-business");
  await expect(owner.locator(".breadcrumbs")).toContainText(
    "Warehouse Business",
  );
  const stat = owner.locator(".stats-grid .stat").first();
  await expect(stat).toBeVisible();
  expect((await stat.boundingBox())!.width).toBeGreaterThan(150);
  expect(
    await owner.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
  await owner.screenshot({
    path: s.directory + "/v3-verified-owner-mobile.png",
  });
  await mobile.close();
});
