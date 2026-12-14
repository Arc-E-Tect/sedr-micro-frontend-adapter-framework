// Scenarios tagged @known-defect expose a defect that has its own issue (see the
// @issue-<number> tag next to it); they are skipped until that issue is fixed.
// Run them with: npx cucumber-js --profile known-defects
const common = [
  'blue-needle-smoke/features/**/*.feature',
  '--require blue-needle-smoke/support/**/*.js',
  '--require blue-needle-smoke/steps/**/*.js'
];

module.exports = {
  default: [...common, '--tags "not @known-defect"'].join(' '),
  'known-defects': [...common, '--tags @known-defect'].join(' ')
};
