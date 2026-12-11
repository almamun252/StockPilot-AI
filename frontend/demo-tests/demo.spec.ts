import { test, expect } from "@playwright/test";
import fs from "node:fs";
import { spawnSync } from "node:child_process";
import { action } from "../e2e/helpers";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
test("all five quick accounts use real authentication; populated dashboards and simulated local advice", async ({
  browser,
}) => {
  test.setTimeout(180000);
  const s = state();
  const names = [
    "Administrator",
    "Warehouse Manager",
    "Warehouse Staff",
    "Farmer",
    "Trader",
  ];
  const roles = [
    "SYSTEM_ADMIN",
    "WAREHOUSE_MANAGER",
    "WAREHOUSE_STAFF",
    "FARMER",
    "TRADER",
  ];
  for (let index = 0; index < 5; index++) {
    const context = await browser.newContext();
    const page = await context.newPage();
    const errors: string[] = [];
    page.on("pageerror", (error) => errors.push(error.name));
    await page.goto(s.web + "/login");
    await expect(
      page.getByRole("heading", { name: "Quick Demo Access" }),
    ).toBeVisible();
    await expect(page.locator(".demo-banner")).toContainText("SYNTHETIC DATA");
    await page
      .getByRole("button", { name: new RegExp("^" + names[index]) })
      .click();
    await expect(page.locator(".sidebar")).toBeVisible();
    const profile = await (
      await page.request.get(s.web + "/api/v1/auth/me")
    ).json();
    expect(profile.role).toBe(roles[index]);
    await expect(page.locator(".demo-banner")).toBeVisible();
    if (index >= 3) {
      await expect(
        page
          .locator(".stat")
          .filter({ hasText: "Stored inventory" })
          .locator("strong"),
      ).not.toHaveText(/Unavailable|^0[.]000 kg$/);
      const sales = await (
        await page.request.get(s.web + "/api/v1/sales-summary")
      ).json();
      expect(Number(sales.revenueBdt)).toBeGreaterThan(0);
    }
    if (index === 4) {
      await page.goto(s.web + "/forecasting");
      await expect(
        page.getByRole("heading", { name: "Forecast history", exact: true }),
      ).toBeVisible();
      await page.goto(s.web + "/advisor");
      await action(page, "Generate recommendation", async (dialog) => {
        await dialog.getByLabel(/^Transport bdt/i).fill("0");
        await dialog.getByLabel(/^Handling bdt/i).fill("0");
        await dialog.getByLabel(/^Other cost bdt/i).fill("0");
      });
      await expect(page.locator(".advice-card").first()).toContainText(
        "LOCAL RULE BASED",
      );
      await expect(page.locator(".advice-card").first()).toContainText(
        "SELL NOW",
      );
      await expect(page.locator(".advice-card").first()).toContainText(
        "SYNTHETIC_DEMO_NOT_REAL_MARKET_DATA",
      );
      await page.screenshot({
        path: s.directory + "/trader-local-advisor.png",
        fullPage: true,
      });
    }
    expect(errors).toEqual([]);
    await context.close();
  }
  const refused = spawnSync(
    "java",
    [
      ...s.argumentsList,
      "--stockpilot.command=reset-demo",
      "--stockpilot.demo.reset-confirmed=true",
    ],
    { cwd: s.root, encoding: "utf8", windowsHide: true, timeout: 30000 },
  );
  expect(refused.status).not.toBe(0);
  expect(refused.stdout + refused.stderr).toContain("Demo backend is active");
  expect((await fetch(s.api + "/api/v1/health")).status).toBe(200);
});
