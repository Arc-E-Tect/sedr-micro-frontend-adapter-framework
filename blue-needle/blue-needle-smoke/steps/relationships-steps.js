const assert = require('node:assert/strict');
const { Given, When, Then } = require('@cucumber/cucumber');
const { panel, textOf, tableRows } = require('../support/ui');

Given(
  '{string} {string} is the {string} of {string} {string}',
  async function (fromFirstName, fromLastName, type, toFirstName, toLastName) {
    const response = await this.api.post('/v1/familyties/relationships', {
      data: { fromFirstName, fromLastName, toFirstName, toLastName, type }
    });
    assert.ok(
      [201, 409].includes(response.status()),
      `Could not make sure the relationship exists: HTTP ${response.status()}`
    );
  }
);

When(
  'I record that {string} {string} is the {string} of {string} {string}',
  async function (fromFirstName, fromLastName, type, toFirstName, toLastName) {
    await this.page.goto('/relationships');
    this.panel = panel(this.page, 'Add Relationship');
    await this.panel.getByPlaceholder('From first name').fill(fromFirstName);
    await this.panel.getByPlaceholder('From last name').fill(fromLastName);
    await this.panel.getByPlaceholder('To first name').fill(toFirstName);
    await this.panel.getByPlaceholder('To last name').fill(toLastName);
    await this.panel.getByPlaceholder(/Relationship type/).fill(type);
    await this.panel.getByRole('button', { name: 'Add Relationship' }).click();
  }
);

When('I search for {string} relations with the last name {string}', async function (type, lastName) {
  await this.page.goto('/relationships');
  this.panel = panel(this.page, 'Find Relations');
  await this.panel.getByPlaceholder(/^Type/).fill(type);
  await this.panel.getByPlaceholder('Last name').fill(lastName);
  await this.panel.getByRole('button', { name: 'Search' }).click();
});

Then('I see the relationship {string} {string} {string} confirmed', async function (from, type, to) {
  assert.equal(
    await textOf(this.panel.locator('.success-banner')),
    `Relationship added: ${from} → ${type} → ${to}`
  );
});

Then('at least one related person is listed', async function () {
  assert.ok((await tableRows(this.panel)).length > 0, 'No related persons are listed');
});

Then('I am told that no {string} relations were found for {string}', async function (type, lastName) {
  assert.equal(
    await textOf(this.panel.locator('p.loading')),
    `No “${type}” relations found for last name “${lastName}”.`
  );
});
