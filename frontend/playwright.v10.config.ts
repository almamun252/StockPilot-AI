import { defineConfig } from "@playwright/test";
import path from "node:path";
process.env.PLAYWRIGHT_BROWSERS_PATH = path.resolve(".playwright");
process.env.STOCKPILOT_V10_TEST = "true";
export default defineConfig({
  testDir: "./v10-tests",
  globalSetup: "./v3-tests/setup.ts",
  workers: 1,
  timeout: 100000,
  use: {
    viewport: { width: 390, height: 844 },
    actionTimeout: 12000,
    trace: "retain-on-failure",
  },
  outputDir: ".e2e/v10-results",
});
