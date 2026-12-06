# Pro by UPI: automatic key emails

Buyers in India pay by UPI and get their Pro key by email automatically. There is no server and no payment
gateway; a free Google Apps Script does the work inside your Gmail.

## How it works

1. In the app, the buyer taps **Pay ₹99 with UPI** and pays `amritpanda@famm`.
2. Most UPI apps report the payment back with its reference number. The app then asks the script's web
   address for the key every 15 seconds and **Pro unlocks by itself**, usually within a minute.
3. If the UPI app doesn't report back, the buyer types the reference number and taps **Unlock Pro**, or uses
   **Email me my key**. An email to the support address opens with their **install code** filled in;
   they add the 12-digit **UPI reference number** (UTR) from their receipt and send it.
4. For email requests, every 5 minutes the script in your Gmail:
   - reads new requests,
   - finds FamApp's "payment received" email with that reference number and an amount of at least ₹99,
     and checks it really came from FamApp (DKIM signature), so a faked email can't unlock Pro,
   - makes sure the reference number was not already used for another phone,
   - replies with a key signed for that install, plus an **Activate Pro** button.
5. The buyer taps **Activate Pro**; ContextBridge opens and unlocks. The app checks the key offline.

Keys are signed with a private key that only the script holds. The app contains just the public key, so nobody
can make keys from the open source code. A key works only on the phone whose install code was in the request
(it survives reinstalls on that phone).

## One-time setup (about 10 minutes)

### 1. The Gmail account

The script must run in the Gmail account where **FamApp's payment emails arrive**, and that address is the
support address buyers write to.

- Best: create a separate Gmail for ContextBridge (it is shown in the app) and set it as your email in FamApp.
- If FamApp can't change its email: auto-forward FamApp's emails from your personal Gmail to the new one
  (Gmail → Settings → Forwarding, then a filter `from:<famapp domain>` → Forward). Step 4 shows whether
  forwarded emails still pass the authenticity check.

### 2. The private key

It is on the build computer at `~/.contextbridge-keys/license-private.pem` (outside the repo). Never share it or
commit it. **Back it up** (for example in a password manager): if it is lost, new keys won't match the
released app.

### 3. Create the script

1. Open <https://script.google.com> while signed in to that Gmail → **New project**. Name it "ContextBridge Pro".
2. Delete the sample code and paste all of [`tools/pro-mailer/Code.gs`](../tools/pro-mailer/Code.gs). Save.
3. **Project Settings** (gear icon) → **Script properties** → add:

   | Property | Value |
   |---|---|
   | `PRIVATE_KEY` | the lines of `license-private.pem` between `BEGIN` and `END` (newlines are fine) |
   | `FAMAPP_DOMAIN` | the domain FamApp's emails come from (after the `@`), for example `famapp.in` |
   | `PRICE` | `99` |

### 4. Check it

1. In the editor choose **checkSetup** → **Run**. Allow the permissions it asks for (Google warns that the app
   is unverified because you wrote it yourself: **Advanced → Go to ContextBridge Pro**).
2. **Execution log** should show "signing works" and your recent FamApp emails with `genuine: true`.

### 5. Turn it on

1. Choose **setup** → **Run**. From now on `processRequests` answers email requests every 5 minutes.
2. **Deploy → New deployment** → type **Web app** → Execute as **Me**, Who has access **Anyone** → **Deploy**.
3. Copy the **Web app URL** (`https://script.google.com/macros/s/.../exec`) and put it in `gradle.properties`
   as `contextbridge.keyServiceUrl`. This is what lets the app unlock by itself right after payment.
   (After changing the code later, use **Deploy → Manage deployments → Edit → New version** so the URL stays the same.)

### 6. Test with a real payment

Pay ₹99 to `amritpanda@famm` from another UPI app or a friend's phone, tap **Email me my key** in the app,
add the reference number and send. Within about 5 minutes the reply arrives; tap **Activate Pro**.

## Handling problems

- Requests the script has handled get the Gmail label **ContextBridge/Pro done**.
- If the payment email isn't found within 6 hours, the buyer is asked to check the number. You can reply by hand.
- To resend a key, remove the label from the request; the script sends the same key again.
- Refunds: there is no automatic revoke; the honor system is intentional for an open source app.
