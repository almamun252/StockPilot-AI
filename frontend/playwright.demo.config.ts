import { defineConfig } from "@playwright/test";
import path from "node:path";
process.env.PLAYWRIGHT_BROWSERS_PATH = path.resolve(".playwright");
export default defineConfig({
  testDir: "./demo-tests",
  globalSetup: "./demo-tests/setup.ts",
  timeout: 180000,
  expect: { timeout: 12000 },
  workers: 1,
  retries: 0,
  reporter: [["list"], ["json", { outputFile: ".e2e/demo-results.json" }]],
  outputDir: ".e2e/demo-results",
  use: {
    actionTimeout: 12000,
    headless: true,
    viewport: { width: 1440, height: 1000 },
    trace: "off",
    video: "off",
    screenshot: "off",
  },
});
