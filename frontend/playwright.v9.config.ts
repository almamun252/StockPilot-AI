import { defineConfig } from "@playwright/test";
import path from "node:path";
process.env.PLAYWRIGHT_BROWSERS_PATH = path.resolve(".playwright");
export default defineConfig({
  testDir: "./v9-tests",
  globalSetup: "./v3-tests/setup.ts",
  workers: 1,
  timeout: 90000,
  expect: { timeout: 15000 },
  outputDir: ".e2e/v9-results",
  use: {
    actionTimeout: 12000,
    viewport: { width: 390, height: 844 },
    trace: "retain-on-failure",
  },
});
