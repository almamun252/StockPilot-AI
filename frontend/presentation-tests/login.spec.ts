import { test, expect, type Page } from "@playwright/test";
import fs from "node:fs";
import { monitor } from "../e2e/helpers";
const state = () => JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8"));
const roles = [
  "Administrator",
  "Warehouse Owner & Manager",
  "Warehouse Staff",
  "Farmer",
  "Trader",
];
const expected = [
  "SYSTEM_ADMIN",
  "WAREHOUSE_MANAGER",
  "WAREHOUSE_STAFF",
  "FARMER",
  "TRADER",
];
test("compact accessible demo modal dismisses and authenticates all five roles through Java", async ({
  browser,
}) => {
  const s = state();
  for (let i = 0; i < roles.length; i++) {
    const context = await browser.newContext({
      viewport:
        i === 4 ? { width: 390, height: 844 } : { width: 1440, height: 1000 },
    });
    const page = await context.newPage();
    const errors: string[] = [];
    monitor(page, errors);
    await page.goto(s.web + "/login");
    const trigger = page.getByRole("button", {
      name: "Quick Demo Access",
      exact: true,
    });
    await expect(trigger).toBeVisible();
    await expect(page.getByRole("dialog")).toHaveCount(0);
    await expect(
      page.getByRole("button", { name: /^Administrator/ }),
    ).toHaveCount(0);
    await expect(page.getByLabel("Email", { exact: true })).toBeVisible();
    await expect(
      page.getByRole("button", { name: "Sign in", exact: true }),
    ).toBeVisible();
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    ).toBe(true);
    if (i === 0) {
      await page.screenshot({ path: s.directory + "/polished-login.png" });
      await trigger.click();
      await expect(page.getByRole("dialog")).toBeVisible();
      await expect(page.locator(".demo-account")).toHaveCount(5);
      await page.keyboard.press("Escape");
      await expect(page.getByRole("dialog")).toHaveCount(0);
      await expect(trigger).toBeFocused();
      await trigger.click();
      await page.getByRole("button", { name: "Close", exact: true }).click();
      await expect(page.getByRole("dialog")).toHaveCount(0);
      await trigger.click();
      await page.locator(".modal-overlay").click({ position: { x: 8, y: 8 } });
      await expect(page.getByRole("dialog")).toHaveCount(0);
    }
    await trigger.click();
    await page.screenshot({
      path: s.directory + "/polished-modal-" + i + ".png",
    });
    const response = page.waitForResponse(
      (r) =>
        r.url().endsWith("/api/v1/auth/login") &&
        r.request().method() === "POST",
    );
    await page
      .getByRole("dialog")
      .getByRole("button", {
        name: new RegExp("^" + roles[i].replace("&", "&")),
      })
      .click();
    expect((await response).status()).toBe(200);
    await expect(page.getByRole("dialog")).toHaveCount(0);
    await expect(page.locator(".topbar .demo-mode-badge")).toHaveText(
      "Demo Mode",
    );
    await expect(page.locator(".main-content .demo-banner")).toHaveCount(0);
    const profile = await (
      await page.request.get(s.web + "/api/v1/auth/me")
    ).json();
    expect(profile.role).toBe(expected[i]);
    expect(profile.displayName).not.toMatch(/Demo|Synthetic|Fictional/);
    await page.waitForLoadState("networkidle");
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    ).toBe(true);
    expect(errors).toEqual([]);
    await context.close();
  }
});
test("Bangla demo labels and disabled-demo visibility", async ({ browser }) => {
  const s = state();
  const context = await browser.newContext({
    viewport: { width: 390, height: 844 },
  });
  const page = await context.newPage();
  await page.goto(s.web + "/login");
  await page.getByRole("button", { name: "বাংলা", exact: true }).click();
  await page
    .getByRole("button", { name: "ডেমো হিসাব দিয়ে প্রবেশ", exact: true })
    .click();
  await expect(
    page
      .getByRole("dialog")
      .getByRole("button", { name: /গুদামের মালিক ও ব্যবস্থাপক/ }),
  ).toBeVisible();
  await page.getByRole("button", { name: "বন্ধ করুন", exact: true }).click();
  await context.close();
  const normal = await browser.newContext();
  const regular = await normal.newPage();
  await regular.route("**/api/v1/demo/status", (route) =>
    route.fulfill({ json: { enabled: false } }),
  );
  await regular.goto(s.web + "/login");
  await expect(
    regular.getByRole("button", { name: "Sign in", exact: true }),
  ).toBeVisible();
  await expect(
    regular.getByRole("button", { name: "Quick Demo Access", exact: true }),
  ).toHaveCount(0);
  await expect(regular.locator(".demo-mode-badge")).toHaveCount(0);
  await normal.close();
});
