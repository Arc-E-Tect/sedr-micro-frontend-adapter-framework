const { Before, After, BeforeAll, AfterAll, setDefaultTimeout } = require('@cucumber/cucumber');
const { chromium, request } = require('playwright-core');

// The Angular dev server: the UI and, through its proxy, the API the UI calls.
const BASE_URL = process.env.BLUE_NEEDLE_URL || 'http://localhost:4200';

setDefaultTimeout(30_000);

let browser;

BeforeAll(async function () {
  browser = await chromium.launch();
});

AfterAll(async function () {
  await browser?.close();
});

Before(async function () {
  this.context = await browser.newContext({ baseURL: BASE_URL });
  this.page = await this.context.newPage();
  this.page.setDefaultTimeout(10_000);
  // Test data is set up through the same proxy the UI uses.
  this.api = await request.newContext({
    baseURL: BASE_URL,
    extraHTTPHeaders: { Accept: 'application/json' }
  });
});

After(async function () {
  await this.context?.close();
  await this.api?.dispose();
});
