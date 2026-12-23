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

// الحماية من المواقع الأخرى
const { localOnly } = require('./guard');
function status(method, headers) {
  let code = 200;
  const res = { status(c) { code = c; return this; }, json() {} };
  localOnly(3000)({ method, headers }, res, () => {});
  return code;
}
assert.strictEqual(status('GET', { host: 'localhost:3000' }), 200);
assert.strictEqual(status('POST', { host: 'localhost:3000', origin: 'http://localhost:3000', 'sec-fetch-site': 'same-origin' }), 200);
assert.strictEqual(status('POST', { host: 'localhost:3000', origin: 'https://evil.example' }), 403);
assert.strictEqual(status('POST', { host: 'localhost:3000', origin: 'null' }), 403);
assert.strictEqual(status('POST', { host: 'localhost:3000', 'sec-fetch-site': 'cross-site' }), 403);
assert.strictEqual(status('GET', { host: 'evil.example:3000' }), 403);
console.log('guard tests ok');
