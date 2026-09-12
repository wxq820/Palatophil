// utils/units.js
// 单位换算表:以克为基准的比例(M6 口径,以后加单位只改这里)
const UNITS = [
  { key: 'g', label: '克', factor: 1 },
  { key: 'liang', label: '两', factor: 50 },
  { key: 'jin', label: '斤', factor: 500 },
  { key: 'kg', label: '千克', factor: 1000 }
];

function toGrams(value, unitKey) {
  const u = UNITS.find(x => x.key === unitKey) || UNITS[0];
  return Number(value) * u.factor;
}

function fromGrams(grams, unitKey) {
  const u = UNITS.find(x => x.key === unitKey) || UNITS[0];
  const v = Number(grams) / u.factor;
  // g 保留 1 位小数;其他单位最多 2 位
  const r = u.key === 'g' ? Math.round(v * 10) / 10 : Math.round(v * 100) / 100;
  return String(r);
}

function label(unitKey) {
  const u = UNITS.find(x => x.key === unitKey);
  return u ? u.label : '克';
}

function nextKey(unitKey) {
  const i = UNITS.findIndex(x => x.key === unitKey);
  return UNITS[(i + 1) % UNITS.length].key;
}

module.exports = { UNITS, toGrams, fromGrams, label, nextKey };
