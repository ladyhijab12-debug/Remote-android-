// برنامج إرسال الصور للزبائن على واتساب — كل زبون كيوصلو الميساج في الخاص بوحدو.
// كيخدم على واتساب ويب (whatsapp-web.js): كتسكاني QR مرة وحدة من التيليفون، ومن بعد
// كتحط الصورة والنص ولائحة الأرقام، والبرنامج كيصيفط لكل واحد في محادثة خاصة.
// حتى زبون ما كيشوف الآخرين، وأي رد كيجيك في الخاص ديال داك الزبون.

const path = require('path');
const fs = require('fs');
const express = require('express');
const multer = require('multer');
const QRCode = require('qrcode');
const { Client, LocalAuth, MessageMedia } = require('whatsapp-web.js');
const { parseContacts } = require('./contacts');
const { localOnly } = require('./guard');

const PORT = Number(process.env.PORT) || 3000;
const MIN_DELAY = Number(process.env.MIN_DELAY_SEC) || 8;   // أقل مدة بين ميساج وميساج (ثواني)
const MAX_DELAY = Number(process.env.MAX_DELAY_SEC) || 20;  // أكثر مدة
const DAILY_LIMIT = Number(process.env.DAILY_LIMIT) || 250; // أقصى عدد ف النهار باش ما يتبلوكاش الرقم

const UPLOAD_DIR = path.join(__dirname, 'uploads');
const LOG_DIR = path.join(__dirname, 'logs');
fs.mkdirSync(UPLOAD_DIR, { recursive: true });
fs.mkdirSync(LOG_DIR, { recursive: true });

// ---------- واتساب ----------
const wa = { status: 'starting', qr: null, me: null };

const puppeteerOpts = { args: ['--no-sandbox', '--disable-setuid-sandbox'] };
if (process.env.CHROME_PATH) puppeteerOpts.executablePath = process.env.CHROME_PATH;

const client = new Client({
  authStrategy: new LocalAuth({ dataPath: path.join(__dirname, '.wwebjs_auth') }),
  puppeteer: puppeteerOpts,
});

client.on('qr', async (qr) => {
  wa.status = 'qr';
  wa.qr = await QRCode.toDataURL(qr, { margin: 1, width: 300 });
  console.log('سكاني QR من الصفحة: http://localhost:' + PORT);
});
client.on('authenticated', () => { wa.status = 'authenticated'; wa.qr = null; });
client.on('auth_failure', (m) => { wa.status = 'auth_failure'; console.error('auth failure', m); });
client.on('ready', () => {
  wa.status = 'ready';
  wa.qr = null;
  wa.me = client.info?.wid?.user || null;
  console.log('واتساب واجد ✔  الرقم:', wa.me);
});
client.on('disconnected', (r) => { wa.status = 'disconnected'; console.warn('disconnected', r); });

client.initialize().catch((e) => {
  wa.status = 'error';
  console.error('ما قدرش يبدا واتساب:', e.message);
});

// ---------- أدوات ----------
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const randomDelay = () => (MIN_DELAY + Math.random() * (MAX_DELAY - MIN_DELAY)) * 1000;

function sentToday() {
  const f = path.join(LOG_DIR, new Date().toISOString().slice(0, 10) + '.jsonl');
  if (!fs.existsSync(f)) return 0;
  return fs.readFileSync(f, 'utf8').split('\n').filter((l) => l.includes('"ok":true')).length;
}
function logResult(entry) {
  const f = path.join(LOG_DIR, new Date().toISOString().slice(0, 10) + '.jsonl');
  fs.appendFileSync(f, JSON.stringify({ at: new Date().toISOString(), ...entry }) + '\n');
}

// ---------- الإرسال ----------
let job = null; // { total, done, ok, failed, results[], running, stop }

async function runJob(contacts, caption, imagePath) {
  const media = imagePath ? MessageMedia.fromFilePath(imagePath) : null;
  for (let i = 0; i < contacts.length; i++) {
    if (job.stop) break;
    const c = contacts[i];
    const text = (caption || '').replace(/\{name\}|\{الاسم\}/g, c.name || '').trim();
    const r = { number: c.number, name: c.name, ok: false, error: null };
    try {
      const id = await client.getNumberId(c.number);
      if (!id) throw new Error('هاد الرقم ما عندوش واتساب');
      const chatId = id._serialized; // محادثة خاصة 1:1 — ماشي جروب
      if (media) await client.sendMessage(chatId, media, { caption: text || undefined });
      else await client.sendMessage(chatId, text);
      r.ok = true;
      job.ok++;
    } catch (e) {
      r.error = e.message;
      job.failed++;
    }
    job.done++;
    job.results.push(r);
    logResult(r);
    if (i < contacts.length - 1 && !job.stop) await sleep(randomDelay());
  }
  job.running = false;
  if (imagePath) fs.rm(imagePath, () => {});
}

// ---------- الويب ----------
const app = express();
app.disable('x-powered-by');
app.use(localOnly(PORT)); // خاص يكون قبل كلشي
const upload = multer({
  dest: UPLOAD_DIR,
  limits: { fileSize: 16 * 1024 * 1024 },
  fileFilter: (_req, file, cb) => cb(null, /^(image|video)\//.test(file.mimetype)),
});
app.use(express.json({ limit: '2mb' }));
app.use(express.static(path.join(__dirname, 'public')));

app.get('/api/status', (_req, res) => {
  res.json({
    wa, sentToday: sentToday(), dailyLimit: DAILY_LIMIT,
    delay: [MIN_DELAY, MAX_DELAY],
    job: job && { total: job.total, done: job.done, ok: job.ok, failed: job.failed,
      running: job.running, results: job.results.slice(-200) },
  });
});

// جيب الأسماء المسجلة في التيليفون (ماشي الجروبات)
app.get('/api/contacts', async (_req, res) => {
  if (wa.status !== 'ready') return res.status(409).json({ error: 'واتساب مازال ما واجدش' });
  try {
    const list = (await client.getContacts())
      .filter((c) => c.isMyContact && c.isUser && !c.isGroup && !c.isMe && c.number)
      .map((c) => ({ number: c.number, name: c.name || c.pushname || '' }));
    res.json(list);
  } catch (e) {
    res.status(500).json({ error: e.message });
  }
});

app.post('/api/send', upload.single('image'), async (req, res) => {
  const cleanup = () => req.file && fs.rm(req.file.path, () => {});
  if (wa.status !== 'ready') { cleanup(); return res.status(409).json({ error: 'واتساب مازال ما واجدش، سكاني QR أولاً' }); }
  if (job?.running) { cleanup(); return res.status(409).json({ error: 'كاين إرسال خدام دابا' }); }

  const contacts = parseContacts(req.body.contacts);
  const caption = String(req.body.caption || '');
  if (!contacts.length) { cleanup(); return res.status(400).json({ error: 'ما كاين حتى رقم صحيح' }); }
  if (!req.file && !caption.trim()) return res.status(400).json({ error: 'زيد صورة ولا نص' });

  const left = DAILY_LIMIT - sentToday();
  if (contacts.length > left) {
    cleanup();
    return res.status(400).json({ error: `بقا ليك ${Math.max(left, 0)} ميساج اليوم فقط (الحد ${DAILY_LIMIT}) باش ما يتبلوكاش الرقم` });
  }

  let imagePath = null;
  if (req.file) {
    // نخليو الامتداد الأصلي باش واتساب يعرف نوع الملف
    imagePath = req.file.path + path.extname(req.file.originalname || '.jpg');
    fs.renameSync(req.file.path, imagePath);
  }

  job = { total: contacts.length, done: 0, ok: 0, failed: 0, results: [], running: true, stop: false };
  runJob(contacts, caption, imagePath).catch((e) => { console.error(e); job.running = false; });
  res.json({ started: true, total: contacts.length });
});

app.post('/api/stop', (_req, res) => {
  if (job) job.stop = true;
  res.json({ stopping: true });
});

app.post('/api/logout', async (_req, res) => {
  try { await client.logout(); } catch {}
  wa.status = 'disconnected';
  res.json({ ok: true });
});

// كيخدم غير على هاد الجهاز (ماشي على الشبكة) باش حتى واحد آخر ما يستعملو
app.listen(PORT, '127.0.0.1', () => {
  console.log(`افتح المتصفح على: http://localhost:${PORT}`);
});
