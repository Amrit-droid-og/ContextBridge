/**
 * ContextBridge Pro key service (Google Apps Script).
 *
 * Runs in the Gmail account that receives FamApp's "You received ₹… in your FamX account" emails.
 *
 * - Web app (doGet): the app calls ?code=<install code>&ref=<UPI reference number> right after the
 *   buyer pays and gets the key back as soon as the payment email has arrived.
 * - Email (processRequests, every 5 minutes): answers "ContextBridge Pro key request" emails the same way.
 *
 * A payment counts only if the FamApp email passed DKIM for FamApp's own domain (so a faked email can't
 * unlock Pro), is for at least PRICE, and has not been claimed by another phone. It is matched by the
 * UPI reference number in FamApp's email (an exact 12-digit match), else by the install code in the UPI
 * note. The amount is read only from FamApp's "You received ₹X" line, so other amounts in the email
 * (balance, offers) can't count.
 *
 * Security:
 * - The signing key lives only in Script properties (PRIVATE_KEY), never in this code, so the code is
 *   safe to share. Keys are bound to one install code and checked offline by the app.
 * - Each payment and each reference number can be used by one phone only (with a lock against races).
 * - Only Gmail's own authentication check (the top Authentication-Results header) is trusted, so a
 *   forged email that carries its own "dkim=pass" line is refused.
 * - Requests are rate-limited per install code, per reference number and overall; nothing is stored for
 *   requests that don't match a payment.
 *
 * Setup: docs/PRO_EMAIL_SETUP.md.
 */

const PRICE = 29;
const PAYMENT_SUBJECT = 'in your FamX account';
const SENDER_PATTERN = /(^|\.)(fam|trio)[\w-]*\.[a-z.]+$/i; // FamApp's sending domain must look like this
const REQUEST_SUBJECT = 'ContextBridge Pro key request';
const ACTIVATE_URL = 'https://amrit-droid-og.github.io/ContextBridge/activate.html#key=';
const DONE_LABEL = 'ContextBridge/Pro done';
const GIVE_UP_HOURS = 6;          // email requests: reply "payment not found" after this long
const PAYMENT_MAX_AGE = '30d';    // payments older than this can't be used
const LIMIT_PER_10_MIN = 60;      // requests per install code / reference number (the app asks every 15 s)
const LIMIT_ALL_PER_10_MIN = 1500; // all requests together, so a flood can't use up the Gmail quota
const SELF_TEST_CODE = 'SELF0-TEST0'; // contains 0, which install codes never do, so this key unlocks nothing

// ---------------------------------------------------------------- web app

/** GET ?code=XXXXX-XXXXX&ref=123456789012 → {status: ok, key} | {status: pending} | {status: error, message} */
function doGet(e) {
  const p = (e && e.parameter) || {};
  // ?selftest=1 signs a key for a code no phone can have, so the developer can check the signing key.
  if (p.selftest) return json({ status: 'ok', key: makeKey(SELF_TEST_CODE) });
  const code = String(p.code || '').toUpperCase();
  const ref = String(p.ref || '').replace(/\D/g, '');
  let out;
  if (!validCode(code) || !/^\d{12}$/.test(ref)) {
    out = { status: 'error', message: 'Enter the 12-digit UPI reference number from your payment receipt.' };
  } else if (!allowed('all', LIMIT_ALL_PER_10_MIN) || !allowed('c_' + code) || !allowed('r_' + ref)) {
    out = { status: 'pending' }; // too many requests: the app keeps waiting and tries again later
  } else {
    try { out = check(code, ref); } catch (err) { console.error(err); out = { status: 'pending' }; }
  }
  return json(out);
}

function json(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/** Counts a request for [id]; false once it has made LIMIT_PER_10_MIN requests in the current 10 minutes. */
function allowed(id, limit) {
  const cache = CacheService.getScriptCache();
  const k = 'rl_' + id + '_' + Math.floor(Date.now() / 600000);
  const n = Number(cache.get(k) || 0) + 1;
  cache.put(k, String(n), 660);
  return n <= (limit || LIMIT_PER_10_MIN);
}

// ---------------------------------------------------------------- email requests

function processRequests() {
  const done = GmailApp.getUserLabelByName(DONE_LABEL) || GmailApp.createLabel(DONE_LABEL);
  const threads = GmailApp.search('subject:"' + REQUEST_SUBJECT + '" -label:"' + DONE_LABEL + '" newer_than:14d', 0, 30);
  for (const thread of threads) {
    const msg = thread.getMessages()[0];
    const req = parseRequest(msg.getPlainBody());
    if (!req.code || !req.ref) {
      reply(thread, 'We could not read your request.\n\nPlease open ContextBridge → Settings → ContextBridge Pro, enter the ' +
        '12-digit UPI reference number (UTR) from your payment receipt and tap the button there.');
      thread.addLabel(done);
      continue;
    }
    const result = check(req.code, req.ref);
    if (result.status === 'ok') {
      sendKey(thread, req.code, result.key);
      thread.addLabel(done);
    } else if (result.status === 'error') {
      reply(thread, result.message + '\n\nIf you think this is a mistake, reply to this email.');
      thread.addLabel(done);
    } else if ((Date.now() - msg.getDate().getTime()) / 3600000 > GIVE_UP_HOURS) {
      reply(thread, 'We could not find a payment of ₹' + PRICE + ' with UPI reference number ' + req.ref + '.\n\n' +
        'Please check the number in your payment receipt (12 digits, often called UTR or UPI Ref No.) and send a new ' +
        'request from the app. If you were charged, reply to this email and we will sort it out.');
      thread.addLabel(done);
    }
  }
}

// ---------------------------------------------------------------- checking a purchase

function check(code, ref) {
  const props = PropertiesService.getScriptProperties();
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const usedBy = props.getProperty('ref_' + ref);
    if (usedBy === code) return { status: 'ok', key: makeKey(code) };
    if (usedBy) return { status: 'error', message: 'This UPI reference number (' + ref + ') was already used to activate another phone.' };

    const payment = findPayment(code, ref);
    if (!payment) return { status: 'pending' };
    props.setProperty('msg_' + payment.id, code);
    props.setProperty('ref_' + ref, code);
    return { status: 'ok', key: makeKey(code) };
  } finally {
    lock.releaseLock();
  }
}

/** The FamApp payment email that pays for this request, or null. */
function findPayment(code, ref) {
  const props = PropertiesService.getScriptProperties();
  const free = payments().filter(function (p) {
    const owner = props.getProperty('msg_' + p.id);
    return !owner || owner === code;
  });
  const exactRef = new RegExp('(^|\\D)' + ref + '(\\D|$)');
  return free.find(function (p) { return exactRef.test(p.text); }) ||
    free.find(function (p) { return p.text.toUpperCase().indexOf(code) >= 0; }) || null;
}

/** Genuine FamApp payment emails of at least PRICE from the last PAYMENT_MAX_AGE. */
function payments() {
  const domain = famDomain();
  if (!domain) return [];
  const out = [];
  GmailApp.search('from:' + domain + ' subject:"' + PAYMENT_SUBJECT + '" newer_than:' + PAYMENT_MAX_AGE, 0, 100).forEach(function (t) {
    t.getMessages().forEach(function (m) {
      if (m.getSubject().indexOf(PAYMENT_SUBJECT) < 0 || !genuine(m, domain)) return;
      const text = m.getSubject() + '\n' + m.getPlainBody();
      const amount = receivedAmount(m.getSubject(), m.getPlainBody());
      if (amount >= PRICE) out.push({ id: m.getId(), date: m.getDate().getTime(), text: text, amount: amount });
    });
  });
  return out;
}

/** FamApp's sending domain, learned once from a genuine payment email already in the inbox. */
function famDomain() {
  const props = PropertiesService.getScriptProperties();
  const known = props.getProperty('FAMAPP_DOMAIN');
  if (known) return known;
  const threads = GmailApp.search('subject:"' + PAYMENT_SUBJECT + '"', 0, 10);
  for (const t of threads) {
    for (const m of t.getMessages()) {
      const d = senderDomain(m);
      if (d && SENDER_PATTERN.test(d) && genuine(m, d)) {
        props.setProperty('FAMAPP_DOMAIN', d);
        return d;
      }
    }
  }
  return null;
}

function senderDomain(msg) {
  return ((msg.getFrom().match(/@([\w.-]+)/) || [])[1] || '').toLowerCase();
}

/** Sent from [domain] and signed by it (DKIM pass), so it can't be a faked email. */
function genuine(msg, domain) {
  const from = senderDomain(msg);
  if (from !== domain && !from.endsWith('.' + domain)) return false;
  const raw = msg.getRawContent();
  // Unfold the headers, then look only at the topmost Authentication-Results: Gmail adds it on arrival,
  // above any such header a sender may have put in the email.
  const headers = raw.slice(0, raw.search(/\r?\n\r?\n/)).replace(/\r?\n[ \t]+/g, ' ').split(/\r?\n/);
  const auth = headers.find(function (h) { return /^authentication-results:/i.test(h); }) || '';
  if (!/^authentication-results:\s*mx\.google\.com\s*;/i.test(auth)) return false;
  const d = domain.replace(/\./g, '\\.');
  return new RegExp('dkim=pass[^;]*header\\.(i|d)=@?([\\w-]+\\.)*' + d + '\\b', 'i').test(auth);
}

// ---------------------------------------------------------------- helpers

function validCode(code) { return /^[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}$/.test(code); }

/** Install code and 12-digit UPI reference number from a request email. */
function parseRequest(text) {
  const code = (text.match(/\b([A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5})\b/) || [])[1] || null;
  const refLine = (text.match(/reference[^\n]*?(\d[\d\s]{10,20}\d)/i) || [])[1];
  const anyRef = (text.replace(/\b[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}\b/g, '').match(/\b(\d{12})\b/) || [])[1];
  const ref = refLine ? refLine.replace(/\s/g, '') : anyRef;
  return { code: code, ref: ref && /^\d{12}$/.test(ref) ? ref : null };
}

/**
 * The amount received, from FamApp's subject "You received ₹200.0 in your FamX account" (or the same
 * "received ₹X" phrase in the body). Other amounts in the email are ignored. 0 if not found.
 */
function receivedAmount(subject, body) {
  const re = /received\s*(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)/i;
  const m = subject.match(re) || body.match(re);
  return m ? Number(m[1].replace(/,/g, '')) : 0;
}

function makeKey(code) {
  const stored = PropertiesService.getScriptProperties().getProperty('PRIVATE_KEY');
  if (!stored) throw new Error('No signing key: add PRIVATE_KEY in Project Settings → Script properties');
  const body = stored.replace(/-----[^-]+-----/g, '').replace(/\s+/g, '');
  const pem = '-----BEGIN PRIVATE KEY-----\n' + body.match(/.{1,64}/g).join('\n') + '\n-----END PRIVATE KEY-----\n';
  const sig = Utilities.computeRsaSha256Signature('CB1|' + code, pem);
  return 'CB1.' + Utilities.base64EncodeWebSafe(sig).replace(/=+$/, '');
}

function sendKey(thread, code, key) {
  const link = ACTIVATE_URL + key;
  const text = 'Thank you for buying ContextBridge Pro!\n\nOpen this link on your phone to activate it:\n' + link + '\n\n' +
    'Or copy this key into ContextBridge → Settings → ContextBridge Pro:\n' + key + '\n\n' +
    'The key works on the phone with install code ' + code + ', and keeps working if you reinstall the app there.';
  const html = '<p>Thank you for buying <b>ContextBridge Pro</b>!</p>' +
    '<p><a href="' + link + '" style="display:inline-block;padding:12px 22px;border-radius:999px;background:#4f46e5;color:#fff;text-decoration:none;font-weight:600">Activate Pro</a></p>' +
    '<p>Open the button on the phone you bought it for. If it doesn\'t work, copy this key into ContextBridge → Settings → ContextBridge Pro:</p>' +
    '<p style="font-family:monospace;font-size:12px;word-break:break-all;background:#f1f0fb;padding:10px;border-radius:8px">' + key + '</p>' +
    '<p style="color:#666;font-size:13px">The key works on the phone with install code ' + code + ', and keeps working if you reinstall the app there.</p>';
  thread.reply(text, { htmlBody: html, name: 'ContextBridge' });
}

function reply(thread, text) { thread.reply(text, { name: 'ContextBridge' }); }

// ---------------------------------------------------------------- setup

/** Run once: checks the key, finds FamApp's emails and starts the 5-minute email check. */
function setup() {
  Logger.log('1. Signing: ' + (makeKey('ABCDE-FGHJK').length > 300 ? 'works' : 'FAILED'));
  const domain = famDomain();
  Logger.log('2. FamApp emails: ' + (domain ? 'found, sent from ' + domain : 'NOT FOUND yet. Receive any payment in FamApp, then run setup again.'));
  if (domain) {
    const list = payments();
    Logger.log('   Payments of ₹' + PRICE + ' or more (last ' + PAYMENT_MAX_AGE + '): ' + list.length);
    const sample = GmailApp.search('from:' + domain + ' subject:"' + PAYMENT_SUBJECT + '"', 0, 1)[0];
    if (sample) {
      const text = sample.getMessages()[0].getPlainBody();
      Logger.log('   Latest email contains a 12-digit reference number: ' + (/\b\d{12}\b/.test(text) ? 'yes' : 'NO: buyers must email their install code; tell the developer'));
    }
  }
  ScriptApp.getProjectTriggers().forEach(function (t) { ScriptApp.deleteTrigger(t); });
  ScriptApp.newTrigger('processRequests').timeBased().everyMinutes(5).create();
  Logger.log('3. Email requests: checked every 5 minutes.');
  Logger.log('Next: Deploy → New deployment → Web app (Execute as: Me, Who has access: Anyone) and send the Web app URL.');
}
