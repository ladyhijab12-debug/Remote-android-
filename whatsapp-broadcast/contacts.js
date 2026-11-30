// قراءة لائحة الأرقام وتصحيحها
const COUNTRY_CODE = (process.env.COUNTRY_CODE || '212').replace(/\D/g, ''); // المغرب افتراضياً

function normalizeNumber(raw) {
  let n = String(raw).replace(/[^\d+]/g, '');
  if (n.startsWith('+')) n = n.slice(1);
  else if (n.startsWith('00')) n = n.slice(2);
  else if (n.startsWith('0')) n = COUNTRY_CODE + n.slice(1); // 06xxxxxxxx → 2126xxxxxxxx
  return n.length >= 8 && n.length <= 15 ? n : null;
}

// كل سطر: رقم، أو "رقم, سمية" أو "سمية, رقم"
function parseContacts(text) {
  const seen = new Set();
  const out = [];
  for (const line of String(text || '').split(/\r?\n/)) {
    if (!line.trim()) continue;
    const parts = line.split(/[,;\t]/).map((s) => s.trim()).filter(Boolean);
    let number = null;
    let name = '';
    for (const p of parts) {
      const n = /\d{6,}/.test(p.replace(/\D/g, '')) ? normalizeNumber(p) : null;
      if (n && !number) number = n; else if (!name) name = p;
    }
    if (number && !seen.has(number)) { seen.add(number); out.push({ number, name }); }
  }
  return out;
}

module.exports = { normalizeNumber, parseContacts };
