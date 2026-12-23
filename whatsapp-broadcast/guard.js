// حماية: غير الصفحة ديال البرنامج نفسها تقدر تهضر معاه.
// بلا هاد الشي، أي موقع محلول فنفس المتصفح يقدر يصيفط ميساجات من واتساب ديالك
// (CSRF) ولا يقرا الأرقام ديال الزبائن (DNS rebinding).
function localOnly(port) {
  const hosts = new Set([`localhost:${port}`, `127.0.0.1:${port}`]);
  if (port === 80) { hosts.add('localhost'); hosts.add('127.0.0.1'); }
  const origins = new Set([...hosts].map((h) => `http://${h}`));
  return (req, res, next) => {
    const { host, origin } = req.headers;
    const site = req.headers['sec-fetch-site'];
    const read = req.method === 'GET' || req.method === 'HEAD';
    const ok = hosts.has(host)
      && (origin === undefined || origins.has(origin))
      && (read || site === undefined || site === 'same-origin');
    if (!ok) return res.status(403).json({ error: 'ممنوع' });
    next();
  };
}

module.exports = { localOnly };
