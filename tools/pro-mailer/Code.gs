/**
 * ContextBridge Pro key mailer (Google Apps Script).
 *
 * Runs every 5 minutes inside the Gmail account that receives both FamApp's "payment received"
 * emails and buyers' key requests. For each request it:
 *   1. reads the install code and the 12-digit UPI reference number,
 *   2. finds FamApp's email for that reference number (checked to really come from FamApp) with
 *      an amount of at least PRICE,
 *   3. makes sure the reference number has not been used for another install,
 *   4. replies with a key signed for that install.
 *
 * It is also deployed as a web app: the app calls it with ?code=&ref= right after payment and gets
 * the key back at once, so most buyers never need to send an email.
 *
 * Setup: see docs/PRO_EMAIL_SETUP.md. Script properties (Project Settings → Script properties):
 *   PRIVATE_KEY    the base64 lines of license-private.pem, without the BEGIN/END lines
 *   FAMAPP_DOMAIN  the domain FamApp's emails come from, e.g. famapp.in
 *   PRICE          99
 */

const SUBJECT = 'ContextBridge Pro key request';
const ACTIVATE_URL = 'https://amrit-droid-og.github.io/ContextBridge/activate.html#key=';
const DONE_LABEL = 'ContextBridge/Pro done';
const GIVE_UP_HOURS = 6; // reply "payment not found" after this long

function processRequests() {
  const props = PropertiesService.getScriptProperties();
  const domain = (props.getProperty('FAMAPP_DOMAIN') || '').trim();
  const price = Number(props.getProperty('PRICE') || '99');
  if (!domain || !props.getProperty('PRIVATE_KEY')) throw new Error('Set FAMAPP_DOMAIN and PRIVATE_KEY in Script properties');
  const done = GmailApp.getUserLabelByName(DONE_LABEL) || GmailApp.createLabel(DONE_LABEL);

  const threads = GmailApp.search('subject:"' + SUBJECT + '" -label:"' + DONE_LABEL + '" newer_than:14d', 0, 30);
  for (const thread of threads) {
    const msg = thread.getMessages()[0];
    const req = parseRequest(msg.getPlainBody());

    if (!req.code || !req.ref) {
      reply(thread, 'We could not read your request.\n\nPlease open ContextBridge → Settings → ContextBridge Pro and tap ' +
        '"Email me my key" so the install code is filled in, then add the 12-digit UPI reference number ' +
        '(UTR) from your payment receipt.');
      thread.addLabel(done);
      continue;
    }

    const result = check(req.code, req.ref);
    if (result.status === 'error') {
      reply(thread, result.message + '\n\nIf you think this is a mistake, reply to this email.');
      thread.addLabel(done);
      continue;
    }
    if (result.status === 'ok') {
      sendKey(thread, req.code);
      thread.addLabel(done);
      continue;
    }

    const ageHours = (Date.now() - msg.getDate().getTime()) / 3600000;
    if (ageHours > GIVE_UP_HOURS) {
      reply(thread, 'We could not find a payment of ₹' + price + ' with UPI reference number ' + req.ref + '.\n\n' +
        'Please check the number in your payment receipt (it is 12 digits, often called UTR or UPI Ref No.) and ' +
        'send a new request from the app. If you were charged, reply to this email and we will sort it out.');
      thread.addLabel(done);
    }
    // otherwise: FamApp's email may not have arrived yet; try again on the next run
  }
}

/**
 * Checks a purchase: {status: 'ok', key} if the payment is found and the reference number is free (or
 * already belongs to this install), {status: 'error', message} if it belongs to another install,
 * {status: 'pending'} if FamApp's email hasn't arrived (yet).
 */
function check(code, ref) {
  const props = PropertiesService.getScriptProperties();
  const domain = (props.getProperty('FAMAPP_DOMAIN') || '').trim();
  const price = Number(props.getProperty('PRICE') || '99');
  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const usedBy = props.getProperty('ref_' + ref);
    if (usedBy && usedBy !== code) {
      return { status: 'error', message: 'This UPI reference number (' + ref + ') was already used to activate another phone.' };
    }
    if (usedBy === code || findPayment(ref, domain, price)) {
      props.setProperty('ref_' + ref, code);
      return { status: 'ok', key: makeKey(code) };
    }
    return { status: 'pending' };
  } finally {
    lock.releaseLock();
  }
}

/** Web app endpoint used by the app: GET ?code=XXXXX-XXXXX&ref=123456789012 */
function doGet(e) {
  const code = String((e && e.parameter.code) || '').toUpperCase();
  const ref = String((e && e.parameter.ref) || '').replace(/\D/g, '');
  let out;
  if (!/^[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}$/.test(code) || !/^\d{12}$/.test(ref)) {
    out = { status: 'error', message: 'Enter the 12-digit UPI reference number from your payment receipt.' };
  } else {
    try { out = check(code, ref); } catch (err) { out = { status: 'pending' }; }
  }
  return ContentService.createTextOutput(JSON.stringify(out)).setMimeType(ContentService.MimeType.JSON);
}

/** Install code (XXXXX-XXXXX) and 12-digit UPI reference number from a request email. */
function parseRequest(text) {
  const code = (text.match(/\b([A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5})\b/) || [])[1] || null;
  const refLine = (text.match(/reference[^\n]*?(\d[\d\s]{10,20}\d)/i) || [])[1];
  const anyRef = (text.replace(/\b[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}\b/g, '').match(/\b(\d{12})\b/) || [])[1];
  const ref = refLine ? refLine.replace(/\s/g, '') : anyRef;
  return { code: code, ref: ref && /^\d{12}$/.test(ref) ? ref : null };
}

/** True if a genuine FamApp email mentions [ref] with an amount of at least [price]. */
function findPayment(ref, domain, price) {
  const threads = GmailApp.search('from:' + domain + ' "' + ref + '" newer_than:30d', 0, 10);
  for (const t of threads) {
    for (const m of t.getMessages()) {
      const body = m.getSubject() + '\n' + m.getPlainBody();
      if (body.indexOf(ref) < 0) continue;
      if (!fromDomain(m, domain)) continue;
      if (amounts(body).some(function (a) { return a >= price; })) return true;
    }
  }
  return false;
}

/** The email passed DKIM for [domain], so it really comes from FamApp and not from someone faking the sender. */
function fromDomain(msg, domain) {
  const raw = msg.getRawContent();
  const headers = raw.slice(0, raw.search(/\r?\n\r?\n/));
  const d = domain.replace(/\./g, '\\.');
  const fromOk = new RegExp('^From:[^\\n]*@([\\w-]+\\.)*' + d + '\\b', 'im').test(headers);
  const dkimOk = new RegExp('dkim=pass[^;]*header\\.(i|d)=@?([\\w-]+\\.)*' + d + '\\b', 'i').test(headers);
  return fromOk && dkimOk;
}

/** Rupee amounts in a text: ₹99, Rs. 99.00, INR 99. */
function amounts(text) {
  const out = [];
  const re = /(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)/gi;
  let m;
  while ((m = re.exec(text))) out.push(Number(m[1].replace(/,/g, '')));
  return out;
}

function makeKey(code) {
  const body = PropertiesService.getScriptProperties().getProperty('PRIVATE_KEY').replace(/-----[^-]+-----/g, '').replace(/\s+/g, '');
  const pem = '-----BEGIN PRIVATE KEY-----\n' + body.match(/.{1,64}/g).join('\n') + '\n-----END PRIVATE KEY-----\n';
  const sig = Utilities.computeRsaSha256Signature('CB1|' + code, pem);
  return 'CB1.' + Utilities.base64EncodeWebSafe(sig).replace(/=+$/, '');
}

function sendKey(thread, code) {
  const key = makeKey(code);
  const link = ACTIVATE_URL + key;
  const text = 'Thank you for buying ContextBridge Pro!\n\n' +
    'Open this link on your phone to activate it:\n' + link + '\n\n' +
    'Or copy this key into ContextBridge → Settings → ContextBridge Pro:\n' + key + '\n\n' +
    'The key works on the phone with install code ' + code + ', and keeps working if you reinstall the app there.';
  const html = '<p>Thank you for buying <b>ContextBridge Pro</b>!</p>' +
    '<p><a href="' + link + '" style="display:inline-block;padding:12px 22px;border-radius:999px;background:#4f46e5;color:#fff;text-decoration:none;font-weight:600">Activate Pro</a></p>' +
    '<p>Open the button on the phone you bought it for. If it doesn\'t work, copy this key into ContextBridge → Settings → ContextBridge Pro:</p>' +
    '<p style="font-family:monospace;font-size:12px;word-break:break-all;background:#f1f0fb;padding:10px;border-radius:8px">' + key + '</p>' +
    '<p style="color:#666;font-size:13px">The key works on the phone with install code ' + code + ', and keeps working if you reinstall the app there.</p>';
  thread.reply(text, { htmlBody: html, name: 'ContextBridge' });
}

function reply(thread, text) {
  thread.reply(text, { name: 'ContextBridge' });
}

/** Run once after setup: creates the 5-minute trigger. */
function setup() {
  ScriptApp.getProjectTriggers().forEach(function (t) { ScriptApp.deleteTrigger(t); });
  ScriptApp.newTrigger('processRequests').timeBased().everyMinutes(5).create();
  Logger.log('Trigger created. processRequests will run every 5 minutes.');
}

/** Run to check the setup: signs a test key and shows the latest FamApp emails it can see. */
function checkSetup() {
  const props = PropertiesService.getScriptProperties();
  const domain = props.getProperty('FAMAPP_DOMAIN');
  Logger.log('Test key for ABCDE-FGHJK: ' + makeKey('ABCDE-FGHJK').slice(0, 40) + '... (signing works)');
  const threads = GmailApp.search('from:' + domain + ' newer_than:30d', 0, 3);
  Logger.log('FamApp emails found: ' + threads.length);
  threads.forEach(function (t) {
    const m = t.getMessages()[0];
    Logger.log('- ' + m.getSubject() + ' | genuine: ' + fromDomain(m, domain) + ' | amounts: ' + amounts(m.getPlainBody()).join(', '));
  });
}
