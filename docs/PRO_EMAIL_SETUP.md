# Pro by UPI: automatic key emails

Buyers in India pay by UPI and get their Pro key by email automatically. There is no server and no payment
gateway; a free Google Apps Script does the work inside your Gmail.

## How it works

1. In the app, the buyer taps **Pay ₹29 with UPI** and pays `amritpanda@fam`.
2. Most UPI apps report the payment back with its reference number. The app then asks the script's web
   address for the key every 15 seconds and **Pro unlocks by itself**, usually within a minute.
3. If the UPI app doesn't report back, the buyer types the reference number and taps **Unlock Pro**, or uses
   **Email me my key**. An email to the support address opens with their **install code** filled in;
   they add the 12-digit **UPI reference number** (UTR) from their receipt and send it.
4. For email requests, every 5 minutes the script in your Gmail:
   - reads new requests,
   - finds FamApp's "You received ₹… in your FamX account" email of at least ₹29 for that payment (by the
     reference number, or the install code in the UPI note, or, if FamApp's emails carry neither, the time of
     payment) and checks it really came from FamApp (DKIM signature), so a faked email can't unlock Pro,
   - makes sure the reference number was not already used for another phone,
   - replies with a key signed for that install, plus an **Activate Pro** button.
5. The buyer taps **Activate Pro**; ContextBridge opens and unlocks. The app checks the key offline.

Keys are signed with a private key that only the script holds. The app contains just the public key, so nobody
can make keys from the open source code. A key works only on the phone whose install code was in the request
(it survives reinstalls on that phone).

## One-time setup (about 5 minutes)

The script runs in **amritprasadpanda@gmail.com**, the Gmail that receives FamApp's
"You received ₹… in your FamX account" emails and buyers' key requests.

### 1. Paste the code

1. Open <https://script.google.com> signed in as amritprasadpanda@gmail.com → **New project**.
   Name it "ContextBridge Pro".
2. Delete the sample code, paste all of [`tools/pro-mailer/Code.gs`](../tools/pro-mailer/Code.gs) and press
   **Save** (Ctrl+S). The code contains no secrets.
   Copy it with `wl-copy < tools/pro-mailer/Code.gs` rather than from a terminal window, which breaks long lines.

### 2. Add the signing key

The private key is on the build computer at `~/.contextbridge-keys/license-private.pem` (outside the repo).
Never commit it, paste it into a chat, or share it. **Back it up** (for example in a password manager): if it is
lost, new keys won't match the released app.

1. On the build computer run `wl-copy < ~/.contextbridge-keys/license-private.pem` (copies it without showing it).
2. In the script editor: **Project Settings** (gear icon, left) → **Script properties** → **Add script property**.
3. Property `PRIVATE_KEY`, value: paste. **Save script properties**.
4. Copy something else so the key doesn't stay on the clipboard.

### 3. Run setup

1. In the toolbar choose **setup** → **Run**.
2. Allow the permissions. Google warns that the app is unverified because you wrote it yourself:
   **Advanced → Go to ContextBridge Pro (unsafe) → Allow**.
3. The **Execution log** should say "Signing: works", "FamApp emails: found, sent from …" and
   "Email requests: checked every 5 minutes". It learns FamApp's address from the payment emails already in
   the inbox, and only trusts emails that FamApp really signed.

### 4. Deploy the web app

1. **Deploy → New deployment** → gear icon → **Web app**.
2. Execute as **Me**, Who has access **Anyone** → **Deploy**.
3. Copy the **Web app URL** (`https://script.google.com/macros/s/.../exec`). It goes in `gradle.properties` as
   `contextbridge.keyServiceUrl`, which lets the app unlock right after payment.
   After changing the code later, use **Deploy → Manage deployments → Edit (pencil) → Version: New version →
   Deploy** so the URL stays the same. Changing Script properties needs no new deployment.
4. Check the signing key: open `<Web app URL>?selftest=1`. It returns a key for a code no phone can have;
   `tools/pro-mailer/check-selftest.sh <Web app URL>` verifies it against the app's public key.

### 5. Test with a real payment

Pay ₹29 to `amritpanda@fam` from another UPI app or a friend's phone, tap **Email me my key** in the app,
add the reference number and send. Within about 5 minutes the reply arrives; tap **Activate Pro**.

## Security

- **Keys:** RSA-2048 signatures over the install code. The app holds only the public key and re-checks the key
  offline every time it starts, so editing the app's settings can't unlock Pro.
- **Payments:** only FamApp emails count whose DKIM check for FamApp's own domain passed in Gmail's own
  `Authentication-Results` header (the topmost one, which Gmail adds on arrival), so a forged email carrying a
  fake "dkim=pass" line is refused. The amount is read only from "You received ₹X" and must be at least ₹29;
  other amounts in the email (balance, offers) are ignored. Payments older than 30 days don't count.
- **Matching:** the reference number must appear in the email as an exact 12-digit number (not part of a longer
  one). Each payment and each reference number unlocks one phone, with a lock against two requests at once.
  Nothing is stored for requests that don't match a payment.
- **Rate limits:** 60 requests per 10 minutes per install code and per reference number, and 1,500 overall.
- **Open source:** the app's code is public, so someone could build a copy with Pro switched on. That can't be
  prevented in an open-source app; the official release from GitHub only unlocks with a signed key.
- **Rotating the key** (if it may have leaked): generate a new one (`openssl genpkey -algorithm RSA -pkeyopt
  rsa_keygen_bits:2048 -out ~/.contextbridge-keys/license-private.pem`), put the public key in
  `gradle.properties` (`contextbridge.licensePublicKey`), update `PRIVATE_KEY` in Script properties, and release
  the app. Existing buyers get a new key by entering their reference number again.

## Handling problems

- **Issue a key by hand** (new phone, special cases): `tools/pro-mailer/issue-key.sh XXXXX-XXXXX` prints the
  key and an Activate link for that install code.

- Requests the script has handled get the Gmail label **ContextBridge/Pro done**.
- If the payment email isn't found within 6 hours, the buyer is asked to check the number. You can reply by hand.
- To resend a key, remove the label from the request; the script sends the same key again.
- Refunds: there is no automatic revoke; the honor system is intentional for an open source app.
