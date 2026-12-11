import {
  expect,
  type Page,
  type APIRequestContext,
  type BrowserContext,
} from "@playwright/test";
import fs from "node:fs";
export const state = () =>
  JSON.parse(fs.readFileSync(".e2e/state.json", "utf8"));
export const day = () =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Dhaka" }).format(
    new Date(),
  );
export const seconds = () => new Date().toISOString().replace(/\.\d{3}Z$/, "Z");
export class Client {
  token = "";
  constructor(readonly request: APIRequestContext) {}
  async call(
    method: string,
    path: string,
    body?: unknown,
    expected = 200,
    headers: Record<string, string> = {},
  ) {
    const r = await this.request.fetch(state().web + "/api/v1" + path, {
      method,
      timeout: 30000,
      data: body,
      headers: {
        ...(method === "GET"
          ? {}
          : {
              "X-CSRF-TOKEN": this.token,
              "Idempotency-Key": crypto.randomUUID(),
            }),
        ...headers,
      },
    });
    expect(r.status(), `${method} ${path} returned ${r.status()}`).toBe(
      expected,
    );
    return r.status() === 204 ? undefined : r.json();
  }
  async login(email: string, password = state().password) {
    this.token = (await this.call("GET", "/auth/csrf")).token;
    const u = await this.call("POST", "/auth/login", { email, password });
    this.token = (await this.call("GET", "/auth/csrf")).token;
    return u;
  }
}
export async function uiLogin(page: Page, email: string) {
  await page.goto(state().web + "/login");
  await page.getByLabel("Email", { exact: true }).fill(email);
  await page.getByLabel("Password", { exact: true }).fill(state().password);
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await expect(page.locator(".sidebar")).toBeVisible();
  // Finish the initial dashboard requests before a full-document test navigation.
  await page.waitForLoadState("networkidle", { timeout: 15000 });
}
export async function action(
  page: Page,
  title: string,
  fill: (dialog: any) => Promise<void> = async () => {},
) {
  await page.getByRole("button", { name: title, exact: true }).click();
  const dialog = page.getByRole("dialog", { name: title, exact: true });
  await expect(dialog).toBeVisible();
  await fill(dialog);
  await dialog.getByRole("button", { name: "Continue", exact: true }).click();
  await dialog.getByRole("button", { name: "Confirm", exact: true }).click();
  await expect(dialog.getByRole("status")).toContainText("Request completed.");
  await dialog.getByRole("button", { name: "Done", exact: true }).click();
}
export async function openRow(page: Page, text: string) {
  const row = page
    .getByRole("row")
    .filter({ hasText: /^[0-9a-f]{8}-/.test(text) ? text.slice(0, 8) : text })
    .first();
  await row.getByRole("button", { name: /^Open / }).click();
}
export async function closeRecord(page: Page) {
  await page
    .getByRole("dialog")
    .last()
    .getByRole("button", { name: "Close", exact: true })
    .click();
}
export async function activeFarmer(admin: Client, tag: string) {
  const email = `${tag}-${crypto.randomUUID()}@example.invalid`;
  const c = new Client(admin.request);
  const farmer = await admin.call(
    "POST",
    "/auth/register",
    {
      email,
      password: state().password,
      displayName: "Synthetic " + tag,
      role: "FARMER",
      phone: "Synthetic",
      address: "Synthetic",
    },
    201,
  );
  await admin.call("POST", `/users/${farmer.id}/status`, {
    status: "ACTIVE",
    reason: "Synthetic approval",
  });
  return { ...farmer, email };
}

// Record only safe diagnostics; never request/response bodies or credential input.
export function monitor(page: Page, failures: string[]) {
  page.on("pageerror", (e) => failures.push("JavaScript " + e.name));
  page.on("console", (message) => {
    if (
      message.type() === "error" &&
      !message.text().startsWith("Failed to load resource:")
    )
      failures.push("Console " + message.text().slice(0, 160));
  });
  page.on("response", (response) => {
    const path = new URL(response.url()).pathname;
    const code = response.status();
    if (!path.startsWith("/api/v1/") || code < 400) return;
    if (code === 401 && path === "/api/v1/auth/me") return;
    if (
      code === 404 &&
      response.request().method() === "GET" &&
      /^\/api\/v1\/batches\/[^/]+\/recommendations\/latest$/.test(path)
    )
      return;
    failures.push(code + " " + response.request().method() + " " + path);
  });
  page.on("requestfailed", (request) => {
    if (
      request.url().includes("/api/v1/") &&
      !request.failure()?.errorText.includes("ERR_ABORTED")
    )
      failures.push("Network " + new URL(request.url()).pathname);
  });
}
