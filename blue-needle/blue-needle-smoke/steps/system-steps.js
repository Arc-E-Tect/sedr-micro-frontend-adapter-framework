const assert = require('node:assert/strict');
const { When, Then } = require('@cucumber/cucumber');
const { textOf } = require('../support/ui');

When('I open the system page', async function () {
  await this.page.goto('/system');
});

Then('the microservice health is shown as {string}', async function (status) {
  const pill = this.page.locator('.status-pill:not(.pill-unknown)');
  assert.equal(await textOf(pill), status);
});
