// Pure catalog checks for the offline player handbook. No browser or game initialization.
const assert = require('node:assert/strict');
const { catalog, keys, isTech, requirements, pathFor } = require('../docs/guide.js');
const total = ids => [...ids].reduce((sum,id) => sum + Number(catalog[id][2]), 0);
assert.equal(keys.length,61);
assert.equal(keys.filter(isTech).length,36);
assert.equal(total(keys.filter(isTech)),1260);
for (const item of keys) {
  const visited = new Set();
  for (const tech of pathFor(item)) {
    assert.ok(isTech(tech) && catalog[tech], tech);
    assert.ok(!visited.has(tech), tech);
    for (const dep of requirements(tech)) assert.ok(visited.has(dep), tech+' needs '+dep);
    visited.add(tech);
  }
  if (isTech(item)) assert.equal([...visited].at(-1),item);
  for (const needed of requirements(item)) assert.ok(visited.has(needed),item);
}
assert.equal(total(pathFor('T07')),200);
assert.equal(total(pathFor('K19')),200);
assert.equal(total(pathFor('T12')),420);
assert.equal(total(pathFor('A04')),340);
assert.equal(total(pathFor('U01')),20);
assert.equal(total(pathFor('U05')),68 + 12 + 24 + 40); // T01–T05, F01–F03
assert.deepEqual([...pathFor('K01')],[]);
console.log('Catalog: all 61 paths, 36 technologies, 1260 points and representative unlocks checked.');
