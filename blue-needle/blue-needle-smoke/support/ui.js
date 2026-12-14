/** The panel on the current page whose heading is `title`. */
function panel(page, title) {
  return page.locator('section.panel', { has: page.getByRole('heading', { name: title, exact: true }) });
}

/** The trimmed text of the first element matching `locator`, once it is visible. */
async function textOf(locator) {
  await locator.first().waitFor({ state: 'visible' });
  return (await locator.first().innerText()).replace(/\s+/g, ' ').trim();
}

/** The rows of the result table in `scope`, each as "first last". */
async function tableRows(scope) {
  const rows = scope.locator('tbody tr');
  await rows.first().waitFor({ state: 'visible' });
  return (await rows.allInnerTexts()).map((row) => row.replace(/\s+/g, ' ').trim());
}

module.exports = { panel, textOf, tableRows };
