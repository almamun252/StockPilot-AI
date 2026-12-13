import { expect, test, type Page } from "@playwright/test";
import fs from "node:fs";
const base = () =>
  JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8")).web as string;
async function login(page: Page, role: string) {
  await page.goto(base() + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page).toHaveURL(base() + "/");
}
function nav(page: Page) {
  return page.locator(".native-bottom");
}
async function get(page: Page, path: string) {
  const response = await page.request.get(base() + "/api/v1" + path);
  expect(response.ok(), await response.text()).toBeTruthy();
  return response.json();
}
async function capture(page: Page, name: string) {
  await expect
    .poll(() =>
      page.evaluate(
        () => document.documentElement.scrollWidth <= window.innerWidth + 1,
      ),
    )
    .toBeTruthy();
  await page.screenshot({
    path: ".e2e/v9-results/" + name + ".png",
    animations: "disabled",
  });
}
test("manager sees authorized real warehouse data and can record an intake inspection", async ({
  page,
}) => {
  await login(page, "Warehouse Owner & Manager");
  const scope = await get(page, "/v3/workspace");
  expect(scope.assignedWarehouses.length).toBeGreaterThan(0);
  const warehouse = scope.assignedWarehouses[0];
  await expect(page.locator(".wh-select summary")).toContainText(
    scope.warehouses[0].name,
  );
  await page.goto(base() + "/?warehouseId=" + warehouse.id);
  const detail = await get(page, "/warehouses/" + warehouse.id);
  await expect(page.locator(".wh-summary")).toContainText("Available capacity");
  await expect(page.getByRole("progressbar")).toHaveAttribute(
    "max",
    String(Number(detail.capacityKg)),
  );
  await expect(
    nav(page).getByRole("link", { name: "Accounts", exact: true }),
  ).toBeVisible();
  await capture(page, "owner-home-en");
  await page
    .locator(".wh-quick")
    .getByRole("link", { name: "New Requests", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Warehouse Tasks" }),
  ).toBeVisible();
  const submitted = await get(
    page,
    "/storage-requests?warehouseId=" + warehouse.id + "&size=100",
  );
  expect(
    submitted.items.filter(
      (row: { status: string }) => row.status === "SUBMITTED",
    ).length,
  ).toBeGreaterThan(0);
  await expect(page.locator(".wh-row").first()).toBeVisible();
  await expect(page.locator(".wh-row").first().locator("img")).toBeVisible();
  await capture(page, "tasks-en");
  await page
    .locator(".wh-row")
    .first()
    .getByRole("link", { name: "View Details", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Storage Request", exact: true }),
  ).toBeVisible();
  const request = new URL(page.url()).pathname.split("/").at(-1);
  const before = await get(
    page,
    "/storage-requests/" + request + "/inspections",
  );
  await page.getByRole("button", { name: "Inspect", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel(/^Condition/).selectOption("GOOD");
  await dialog.getByLabel(/^Accepted/).selectOption("true");
  await dialog.getByLabel(/^Temperature Celsius/i).fill("18");
  await dialog.getByLabel(/^Notes/).fill("V9 isolated inspection");
  await dialog.getByRole("button", { name: "Continue", exact: true }).click();
  await dialog.getByRole("button", { name: "Confirm", exact: true }).click();
  await expect
    .poll(
      async () =>
        (await get(page, "/storage-requests/" + request + "/inspections"))
          .length,
    )
    .toBe(before.length + 1);
  await dialog.getByRole("button", { name: "Done", exact: true }).click();
  await page
    .getByRole("button", { name: "Approve storage", exact: true })
    .click();
  await dialog.getByLabel(/^Reason/).fill("V9 verified accepted intake");
  await dialog.getByRole("button", { name: "Continue", exact: true }).click();
  await dialog.getByRole("button", { name: "Confirm", exact: true }).click();
  await dialog.getByRole("button", { name: "Done", exact: true }).click();
  expect((await get(page, "/storage-requests/" + request)).status).toBe(
    "APPROVED",
  );
  expect(
    (await get(page, "/warehouses/" + warehouse.id)).occupiedCapacityKg,
  ).toBe(detail.occupiedCapacityKg);
  await expect(
    page.getByRole("button", { name: "Receive Products", exact: true }),
  ).toBeVisible();
  await page.goto(base() + "/warehouse/inventory?warehouseId=" + warehouse.id);
  await expect(page.locator(".wh-row").first().locator("img")).toBeVisible();
  await capture(page, "inventory-en");
  await page
    .getByRole("searchbox", { name: "Search product or customer" })
    .fill("zqxv999");
  await expect(page.locator(".wh-row")).toHaveCount(0);
  await expect(
    page.getByText("No matching records", { exact: true }),
  ).toBeVisible();
  await nav(page).getByRole("link", { name: "Warehouse", exact: true }).click();
  await expect(page.locator(".wh-facility").first()).toBeVisible();
  await capture(page, "facilities-en");
  await nav(page).getByRole("link", { name: "Accounts", exact: true }).click();
  await expect(page.locator(".wh-summary")).toContainText("Net Cash Result");
  await capture(page, "accounts-en");
  await nav(page).getByRole("button", { name: "More", exact: true }).click();
  await page.locator(".v7-language").click();
  await page.keyboard.press("Escape");
  await expect(
    page.getByRole("heading", { name: "গুদামের হিসাব" }),
  ).toBeVisible();
  await capture(page, "accounts-bn");
  await nav(page).getByRole("button", { name: "আরও", exact: true }).click();
  await page.locator(".v7-settings-panel button").nth(1).click();
  await page.keyboard.press("Escape");
  await expect(page.locator("html")).toHaveClass(/dark/);
  await capture(page, "accounts-bn-dark");
});
test("staff can reach assigned warehouse tasks and cannot open accounts", async ({
  page,
}) => {
  await login(page, "Warehouse Staff");
  const scope = await get(page, "/v3/workspace");
  expect(scope.assignedWarehouses.length).toBeGreaterThan(0);
  expect(scope.warehouses).toHaveLength(0);
  await expect(
    nav(page).getByRole("link", { name: "Accounts", exact: true }),
  ).toHaveCount(0);
  await expect(page.locator(".wh-summary")).not.toContainText(
    "Received Payments",
  );
  await nav(page).getByRole("link", { name: "Tasks", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Warehouse Tasks" }),
  ).toBeVisible();
  await page.goto(base() + "/warehouse/accounts");
  await expect(page).toHaveURL(base() + "/unauthorized");
  const financial = await page.request.get(
    base() +
      "/api/v1/financial-summary?warehouseId=" +
      scope.assignedWarehouses[0].id,
  );
  expect(financial.status()).toBe(403);
});
test("quality recording and authorized partial release use the warehouse workflows", async ({
  page,
}) => {
  await login(page, "Warehouse Owner & Manager");
  const withdrawals = await get(page, "/withdrawals?size=100");
  const request =
    withdrawals.find(
      (item: { status: string }) => item.status === "APPROVED",
    ) ??
    withdrawals.find((item: { status: string }) => item.status === "SUBMITTED");
  expect(request).toBeTruthy();
  const batchId = request.batchId ?? request.batch_id;
  const batch = await get(page, "/batches/" + batchId);
  const before = await get(
    page,
    "/batches/" + batchId + "/quality-inspections",
  );
  await page.goto(base() + "/warehouse/quality/" + batchId);
  await page
    .getByRole("button", { name: "Inspect Products", exact: true })
    .click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel(/^Condition/).selectOption("GOOD");
  await dialog.getByLabel(/^Temperature Celsius/i).fill("8");
  await dialog.getByLabel(/^Remaining Shelf Days/i).fill("30");
  await dialog.getByLabel(/^Observed Damaged Kg/i).fill("0");
  await dialog.getByLabel(/^Notes/).fill("V9 isolated quality observation");
  await dialog.getByRole("button", { name: "Continue", exact: true }).click();
  await dialog.getByRole("button", { name: "Confirm", exact: true }).click();
  await dialog.getByRole("button", { name: "Done", exact: true }).click();
  expect(
    (await get(page, "/batches/" + batchId + "/quality-inspections")).length,
  ).toBe(before.length + 1);
  expect((await get(page, "/batches/" + batchId)).remainingQuantityKg).toBe(
    batch.remainingQuantityKg,
  );

  await page.goto(base() + "/warehouse/withdrawals/" + request.id);
  if (request.status === "SUBMITTED") {
    await page
      .getByRole("button", { name: "Approve withdrawal", exact: true })
      .click();
    await dialog.getByRole("button", { name: "Continue", exact: true }).click();
    await dialog.getByRole("button", { name: "Confirm", exact: true }).click();
    await dialog.getByRole("button", { name: "Done", exact: true }).click();
  }
  await page
    .getByRole("button", { name: "Release stock", exact: true })
    .click();
  await dialog.getByRole("button", { name: "Continue", exact: true }).click();
  await dialog.getByRole("button", { name: "Confirm", exact: true }).click();
  await dialog.getByRole("button", { name: "Done", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Release completed", exact: true }),
  ).toBeVisible();
  expect((await get(page, "/withdrawals/" + request.id)).status).toBe(
    "EXECUTED",
  );
  expect(
    Number((await get(page, "/batches/" + batchId)).remainingQuantityKg),
  ).toBe(Number(batch.remainingQuantityKg) - Number(request.quantityKg));
});
test("fresh warehouse has a useful empty inventory state", async ({ page }) => {
  test.skip(
    process.env.STOCKPILOT_V6_TEST !== "true",
    "Requires the fresh demo fixture",
  );
  await login(page, "Warehouse Owner & Manager");
  await page.goto(base() + "/warehouse/inventory");
  await expect(
    page.getByText("No products have been stored here yet", { exact: true }),
  ).toBeVisible();
  await expect(page.locator(".wh-row")).toHaveCount(0);
  await expect(
    page
      .locator(".wh-empty")
      .getByRole("link", { name: "Receive Products", exact: true }),
  ).toBeVisible();
  await capture(page, "inventory-empty");
});
