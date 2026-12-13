import config from "./playwright.v10.config";
export default {
  ...config,
  testDir: "./v11-tests",
  outputDir: ".e2e/v11-results",
};
