import { defineConfig } from "@playwright/test";
import path from "node:path";
process.env.PLAYWRIGHT_BROWSERS_PATH = path.resolve(".playwright");
process.env.STOCKPILOT_V6_TEST = "true";
export default defineConfig({
  testDir: "./v8-tests",
  globalSetup: "./v3-tests/setup.ts",
  workers: 1,
  retries: 0,
  timeout: 120000,
  expect: { timeout: 20000 },
  outputDir: ".e2e/v8-results",
  reporter: [["list"]],
  use: {
    headless: true,
    viewport: { width: 390, height: 844 },
    trace: "retain-on-failure",
    video: "off",
  },
});
