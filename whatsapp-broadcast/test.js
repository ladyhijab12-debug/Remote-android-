const assert = require('assert');
const { normalizeNumber, parseContacts } = require('./contacts');
assert.strictEqual(normalizeNumber('0612345678'), '212612345678');
assert.strictEqual(normalizeNumber('+212 6 12 34 56 78'), '212612345678');
assert.strictEqual(normalizeNumber('00212612345678'), '212612345678');
assert.strictEqual(normalizeNumber('abc'), null);
const list = parseContacts('Fatima, 0612345678\n0612345678\n0700000000;Ahmed\n\nhello\n+33 6 11 22 33 44');
assert.deepStrictEqual(list, [
  { number: '212612345678', name: 'Fatima' },
  { number: '212700000000', name: 'Ahmed' },
  { number: '33611223344', name: '' },
]);
console.log('tests ok');
