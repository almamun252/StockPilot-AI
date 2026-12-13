import { expect, test } from "@playwright/test";
import fs from "node:fs";

test("registration preserves known costs and recovers from a rejected complete declaration", async ({
  page,
}) => {
  const base = JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8")).web;
  await page.goto(base + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: /^Farmer/ }).click();
  await expect(page).toHaveURL(base + "/");
  const token = await (
    await page.request.get(base + "/api/v1/auth/csrf")
  ).json();
  const location = await page.request.post(base + "/api/v1/v3/locations", {
    headers: {
      [token.headerName]: token.token,
      "Idempotency-Key": crypto.randomUUID(),
    },
    data: {
      name: "V11 cost fixture",
      storageType: "HOME",
      environment: "NORMAL_ROOM",
      ventilation: "UNKNOWN",
      active: true,
    },
  });
  expect(location.ok(), await location.text()).toBeTruthy();

  async function enterCosts() {
    await page.goto(base + "/add-products");
    await page
      .locator(".v7-picker-grid button")
      .filter({ hasText: /^Potato$/ })
      .click();
    await page.getByRole("button", { name: "Continue", exact: true }).click();
    await page.locator("#quantityKg").fill("10");
  }
  async function review() {
    await page.getByRole("button", { name: "Continue", exact: true }).click();
    await page
      .getByRole("radio", { name: "V11 cost fixture", exact: true })
      .check();
    await page
      .getByRole("button", { name: "Review details", exact: true })
      .click();
  }

  await enterCosts();
  await page
    .getByRole("radio", { name: "Yes, enter cost details.", exact: true })
    .check();
  await page.locator("#acquisitionBdt").fill("500");
  await page.locator("#handlingBdt").fill("10");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await expect(page.locator("#transportBdt")).toBeFocused();
  await expect(page.locator("#transportBdt-feedback")).toContainText(
    "Enter the cost",
  );
  await page.locator("#transportBdt").fill("0");
  await expect(page.getByText("৳510", { exact: false }).first()).toBeVisible();
  await review();

  await page.route(
    "**/api/v1/v3/stocks",
    async (route) => {
      if (route.request().method() !== "POST") return route.continue();
      const invalid = route.request().postDataJSON();
      const response = await route.fetch({
        postData: { ...invalid, transportBdt: null },
      });
      expect(response.status()).toBe(400);
      expect(await response.json()).toMatchObject({
        code: "INCOMPLETE_COSTS",
        fieldErrors: { transportBdt: "EXPLICIT_COST_REQUIRED" },
      });
      await route.fulfill({ response });
    },
    { times: 1 },
  );
  await page
    .getByRole("button", { name: "Confirm product", exact: true })
    .click();
  await expect(page.getByRole("alert")).toContainText(
    "Cost information is incomplete",
  );
  await page
    .getByRole("button", { name: "Correct cost details", exact: true })
    .click();
  await expect(page.locator("#transportBdt")).toBeFocused();
  await expect(page.locator("#quantityKg")).toHaveValue("10");
  await expect(page.locator("#acquisitionBdt")).toHaveValue("500");
  await expect(page.locator("#transportBdt")).toHaveValue("0");
  await expect(page.locator("#handlingBdt")).toHaveValue("10");
  await review();
  await page
    .getByRole("button", { name: "Confirm product", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Product added", exact: true }),
  ).toBeVisible();

  await enterCosts();
  await page
    .getByRole("radio", { name: "Yes, enter cost details.", exact: true })
    .check();
  await page.locator("#transportBdt").fill("25");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByRole("button", {
      name: "Continue with incomplete cost information",
      exact: true,
    })
    .click();
  await expect(page.locator("#transportBdt")).toHaveValue("25");
  await expect(page.locator("#acquisitionBdt")).toHaveValue("");
  await expect(page.getByText("৳25", { exact: false }).first()).toBeVisible();
  await review();
  await expect(page.locator(".v7-review")).toContainText(
    "Complete cost is not known yet.",
  );
  await page
    .getByRole("button", { name: "Confirm product", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Product added", exact: true }),
  ).toBeVisible();

  const stocks = await (
    await page.request.get(base + "/api/v1/v3/stocks")
  ).json();
  expect(
    stocks.map(
      (stock: {
        costs_complete: number;
        remainingInvestmentBdt: string;
        acquisition_paisa: number | null;
      }) => [
        stock.costs_complete,
        stock.remainingInvestmentBdt,
        stock.acquisition_paisa,
      ],
    ),
  ).toEqual([
    [0, "25.00", null],
    [1, "510.00", 50000],
  ]);
});
