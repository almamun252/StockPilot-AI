import { expect, test, type Page } from "@playwright/test";
import fs from "node:fs";
const base = () =>
  JSON.parse(fs.readFileSync(".e2e/demo-state.json", "utf8")).web as string;
const booking = "/v10/bookings";
const tomorrow = () =>
  new Date(Date.now() + 86400000).toISOString().slice(0, 10);
const today = () =>
  new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Dhaka",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
async function login(page: Page, role: string) {
  await page.goto(base() + "/login");
  await page
    .getByRole("button", { name: "Quick Demo Access", exact: true })
    .click();
  await page.getByRole("button", { name: new RegExp("^" + role) }).click();
  await expect(page).toHaveURL(base() + "/");
}
async function request(
  page: Page,
  path: string,
  body?: object,
  expected?: number,
  version?: number,
) {
  const url = base() + "/api/v1" + path;
  const csrf = body
    ? await (await page.request.get(base() + "/api/v1/auth/csrf")).json()
    : null;
  const response = body
    ? await page.request.post(url, {
        data: body,
        headers: {
          [csrf.headerName]: csrf.token,
          "Idempotency-Key": crypto.randomUUID(),
          ...(version == null ? {} : { "If-Match": '\"' + version + '\"' }),
        },
      })
    : await page.request.get(url);
  if (expected != null)
    expect(response.status(), await response.text()).toBe(expected);
  else expect(response.ok(), path + " " + (await response.text())).toBeTruthy();
  return response.status() === 204 ? undefined : response.json();
}
async function snapshot(page: Page, name: string) {
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth + 1,
    ),
  ).toBeTruthy();
  await page.screenshot({
    path: ".e2e/v10-results/" + name + ".png",
    animations: "disabled",
  });
}
test("transfer booking, proposal, receiving, extension and partial release preserve inventory and costs", async ({
  page,
  browser,
}) => {
  const context = await browser.newContext({
      viewport: { width: 390, height: 844 },
    }),
    manager = await context.newPage();
  await login(page, "Farmer");
  await login(manager, "Warehouse Owner & Manager");
  const adminContext = await browser.newContext();
  const admin = await adminContext.newPage();
  await login(admin, "Administrator");
  const managerUser = await request(manager, "/auth/me");
  const fixture = await request(admin, "/warehouses", {
    operatorId: managerUser.id,
    name: "V10 Booking Warehouse",
    location: "Tangail",
    active: true,
  });
  const room = await request(admin, "/storage-units", {
    code: "BOOKING-ROOM",
    warehouseId: fixture.id,
    storageType: "REFRIGERATED",
    capacityKg: "500",
    minimumCelsius: "2",
    maximumCelsius: "10",
    hasAirflow: false,
    active: true,
  });
  await request(manager, "/storage-units/" + room.id + "/rates", {
    effectiveFrom: new Date(Date.now() + 3000)
      .toISOString()
      .replace(/\.\d{3}Z$/, "Z"),
    period: "MONTHLY_30_DAY",
    baseRate: "1.20",
    energyRate: "0.30",
    ventilationRate: "0",
  });
  await adminContext.close();
  const workspace = await request(manager, "/v3/workspace");
  const catalog = await request(page, "/v5/catalog/products?size=100");
  const crop = catalog.items.find(
    (row: { catalogKey: string }) => row.catalogKey === "Potato",
  );
  const warehouses = workspace.assignedWarehouses;
  let chosen: { warehouse: any; unit: any } | undefined;
  for (const warehouse of warehouses) {
    const quotes = await request(
      page,
      booking +
        "/options?" +
        new URLSearchParams({
          productId: crop.id,
          warehouseId: warehouse.id,
          quantityKg: "20",
          arrivalOn: tomorrow(),
          durationDays: "30",
        }),
    );
    const unit = quotes.find(
      (row: { canFit: boolean; rateBdt: string }) => row.canFit && row.rateBdt,
    );
    if (unit) {
      chosen = { warehouse, unit };
      break;
    }
  }
  expect(chosen).toBeTruthy();
  const { warehouse, unit } = chosen!;
  expect(Number(unit.estimatedTotalBdt)).toBeGreaterThan(0);
  expect(Number(unit.estimatedTotalBdt)).toBeCloseTo(
    Number(unit.rateBdt) *
      20 *
      (unit.billingPeriod === "MONTHLY_30_DAY" ? 1 : 30),
    2,
  );
  const location = await request(page, "/v3/locations", {
    name: "V10 isolated stockroom",
    storageType: "HOME",
    environment: "NORMAL_ROOM",
    ventilation: "UNKNOWN",
    active: true,
  });
  const stock = await request(page, "/v3/stocks", {
    productId: crop.id,
    locationId: location.id,
    quantityKg: "50",
    origin: "OWN_HARVEST",
    originOn: today(),
    storedOn: today(),
    acquisitionBdt: "500",
    transportBdt: "0",
    handlingBdt: "0",
    costsComplete: true,
    condition: "NORMAL",
  });
  const capacity = await request(manager, "/warehouses/" + warehouse.id);

  await page.goto(base() + "/store?stock=" + stock.id);
  await expect(
    page.getByRole("combobox", {
      name: "Existing personal stock",
      exact: true,
    }),
  ).toHaveValue(stock.id);
  await page.getByLabel("Requested quantity (kg)").fill("20");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByRole("searchbox", { name: "Search warehouses" })
    .fill(warehouse.name);
  await page
    .getByRole("button", { name: "Select Warehouse", exact: true })
    .click();
  await page.getByLabel("Planned arrival", { exact: true }).fill(tomorrow());
  await expect(
    page.getByLabel("Storage type", { exact: true }),
  ).not.toHaveValue("");
  await snapshot(page, "booking-details-en");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Booking estimate" }),
  ).toBeVisible();
  await snapshot(page, "booking-review-en");
  await page
    .getByRole("button", { name: "Submit Application", exact: true })
    .click();
  await page
    .getByRole("link", { name: "Track Application", exact: true })
    .click();
  const id = new URL(page.url()).searchParams.get("record");
  expect(id).toBeTruthy();
  await snapshot(page, "application-en");
  const plan = await request(page, booking + "/" + id);
  expect(plan.terms.durationDays).toBe(30);
  expect(plan.terms.arrivalOn).toBe(tomorrow());
  expect(
    (await request(page, "/v3/stocks/" + stock.id)).availableQuantityKg,
  ).toBe("30.000");
  await request(
    page,
    "/v3/stocks/" + stock.id + "/sales",
    {
      quantityKg: "31",
      priceBdtPerKg: "50",
      soldOn: today(),
      transportBdt: "0",
      handlingBdt: "0",
      otherBdt: "0",
    },
    409,
  );
  await request(page, booking + "/" + id + "/consent", {}, 403);
  await request(manager, booking + "/" + id + "/consent", {});
  expect(
    (await request(manager, "/warehouses/" + warehouse.id)).occupiedCapacityKg,
  ).toBe(capacity.occupiedCapacityKg);
  await request(manager, booking + "/" + id + "/propose", {
    quantityKg: "18",
    arrivalOn: tomorrow(),
    durationDays: 60,
    storageType: plan.terms.storageType,
  });
  expect(
    (await request(page, booking + "/" + id)).proposal.terms.durationDays,
  ).toBe(60);
  await request(page, booking + "/" + id + "/accept", {});
  expect((await request(page, booking + "/" + id)).terms.quantityKg).toBe(
    "18.000",
  );
  await request(manager, booking + "/" + id + "/arrive", {});
  const product = await request(page, "/products/" + crop.id);
  const inspection = {
    receivedKg: "18",
    condition: "GOOD",
    accepted: true,
    temperatureCelsius: product.minimumCelsius,
    notes: "V10 isolated physical evidence",
  };
  await request(
    manager,
    "/storage-requests/" + id + "/inspections",
    inspection,
  );
  await request(manager, "/storage-requests/" + id + "/decision", {
    approve: true,
    reason: "Inspected and verified",
  });
  const allocation = await request(
    manager,
    "/storage-requests/" + id + "/allocations",
  );
  await request(manager, booking + "/" + id + "/allocate", {
    unitId: allocation.suggestedUnitId,
  });
  await request(
    manager,
    "/storage-requests/" + id + "/inspections",
    inspection,
  );
  const deposited = await request(manager, "/deposits", {
    requestId: id,
    unitId: allocation.suggestedUnitId,
    acceptedKg: "18",
    initialCostBdt: "0",
    expiresOn: tomorrow(),
  });
  expect(deposited.initialCostBdt).toBe("180.00");
  const source = await request(page, "/v3/stocks/" + stock.id);
  expect(source.quantityKg).toBe("32.000");
  expect(source.remainingInvestmentBdt).toBe("320.00");
  const stored = await request(page, booking + "/" + id);
  await request(page, booking + "/" + id + "/extend", { additionalDays: 15 });
  await request(manager, booking + "/" + id + "/revise-extension", {
    additionalDays: 10,
  });
  const extension = await request(
    page,
    booking + "/" + id + "/accept-extension",
    {},
  );
  expect(
    (Date.parse(extension.collectionOn) - Date.parse(stored.collectionOn)) /
      86400000,
  ).toBe(10);
  const withdrawal = await request(page, "/withdrawals", {
    batchId: deposited.id,
    quantityKg: "3",
  });
  await request(manager, "/withdrawals/" + withdrawal.id + "/approve", {});
  const batch = await request(page, "/batches/" + deposited.id);
  await request(
    manager,
    "/withdrawals/" + withdrawal.id + "/release",
    { quantityKg: "3" },
    undefined,
    batch.version,
  );
  expect(
    (await request(page, "/batches/" + deposited.id)).remainingQuantityKg,
  ).toBe("15.000");

  await page.goto(base() + "/my-products");
  await expect(
    page.getByRole("heading", { name: "My Products", exact: true }),
  ).toBeVisible();
  await expect(page.locator(".v10-stock")).toHaveCount(2);
  await snapshot(page, "products-en");
  await page
    .locator(".native-bottom")
    .getByRole("button", { name: "More", exact: true })
    .click();
  await page.locator(".v7-language").click();
  await page.keyboard.press("Escape");
  await snapshot(page, "products-bn");
  const remaining = await request(page, "/withdrawals", {
    batchId: deposited.id,
    quantityKg: "15",
  });
  await request(manager, "/withdrawals/" + remaining.id + "/approve", {});
  const finalBatch = await request(page, "/batches/" + deposited.id);
  await request(
    manager,
    "/withdrawals/" + remaining.id + "/release",
    { quantityKg: "15" },
    undefined,
    finalBatch.version,
  );
  expect((await request(page, "/batches/" + deposited.id)).status).toBe(
    "EMPTY",
  );
  const another = await request(page, booking, {
    productId: crop.id,
    warehouseId: warehouse.id,
    quantityKg: "5",
    arrivalOn: tomorrow(),
    durationDays: 15,
    storageType: plan.terms.storageType,
    sourceStockId: stock.id,
  });
  await request(manager, booking + "/" + another.id + "/propose", {
    quantityKg: "4",
    arrivalOn: tomorrow(),
    durationDays: 30,
    storageType: plan.terms.storageType,
  });
  await request(page, booking + "/" + another.id + "/decline", {});
  expect((await request(page, booking + "/" + another.id)).status).toBe(
    "CANCELLED",
  );
  expect(
    (await request(page, "/v3/stocks/" + stock.id)).availableQuantityKg,
  ).toBe("32.000");
  await context.close();
});
