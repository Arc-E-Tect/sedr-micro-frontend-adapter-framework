const assert = require('node:assert/strict');
const { Given, When, Then } = require('@cucumber/cucumber');
const { panel, textOf, tableRows } = require('../support/ui');

Given('the person {string} {string} exists', async function (firstName, lastName) {
  const response = await this.api.post('/v1/familyties', { data: { firstName, lastName } });
  assert.ok(
    [201, 409].includes(response.status()),
    `Could not make sure ${firstName} ${lastName} exists: HTTP ${response.status()}`
  );
});

When('I add the person {string} {string}', async function (firstName, lastName) {
  await this.page.goto('/persons');
  this.panel = panel(this.page, 'Add Person');
  await this.panel.getByPlaceholder('First name').fill(firstName);
  await this.panel.getByPlaceholder('Last name').fill(lastName);
  await this.panel.getByRole('button', { name: 'Add' }).click();
});

When('I search for persons with the last name {string}', async function (lastName) {
  await this.page.goto('/persons');
  this.panel = panel(this.page, 'Find by Last Name');
  await this.panel.getByPlaceholder('Last name').fill(lastName);
  await this.panel.getByRole('button', { name: 'Search' }).click();
});

When('I delete the person {string} {string}', async function (firstName, lastName) {
  await this.page.goto('/persons');
  this.panel = panel(this.page, 'Delete Person');
  await this.panel.getByPlaceholder('First name').fill(firstName);
  await this.panel.getByPlaceholder('Last name').fill(lastName);
  await this.panel.getByRole('button', { name: 'Delete' }).click();
});

Then('I see the confirmation {string}', async function (expected) {
  assert.equal(await textOf(this.panel.locator('.success-banner')), expected);
});

Then('I see an error message', async function () {
  await this.panel.getByRole('alert').waitFor({ state: 'visible' });
});

Then('the persons found include {string}', async function (fullName) {
  assert.ok((await tableRows(this.panel)).includes(fullName), `"${fullName}" is not among the persons found`);
});

Then('I am told that no persons were found for {string}', async function (lastName) {
  assert.equal(await textOf(this.panel.locator('p.loading')), `No persons found for “${lastName}”.`);
});
