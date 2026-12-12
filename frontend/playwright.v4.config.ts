import { defineConfig } from "@playwright/test";
import path from "node:path";
process.env.PLAYWRIGHT_BROWSERS_PATH = path.resolve(".playwright");
export default defineConfig({
  testDir: "./v4-tests",
  globalSetup: "./v3-tests/setup.ts",
  workers: 1,
  retries: 0,
  timeout: 120000,
  expect: { timeout: 15000 },
  outputDir: ".e2e/v4-results",
  reporter: [["list"], ["json", { outputFile: ".e2e/v4-results.json" }]],
  use: {
    actionTimeout: 15000,
    headless: true,
    viewport: { width: 1280, height: 900 },
    trace: "retain-on-failure",
    video: "off",
  },
});
