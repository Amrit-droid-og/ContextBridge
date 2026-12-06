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
   - finds FamApp's "You received ₹… in your FamX account" email of at least ₹99 for that payment (by the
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

### 1. Make the ready copy

On the build computer run `tools/pro-mailer/make-ready.sh`. It writes
`~/.contextbridge-keys/ContextBridge-Pro-Code.gs`: the script with the private key filled in. Keep that file
private, and **back up** `~/.contextbridge-keys/license-private.pem` (for example in a password manager): if it
is lost, new keys won't match the released app.

### 2. Create the script

1. Open <https://script.google.com> signed in as amritprasadpanda@gmail.com → **New project**.
   Name it "ContextBridge Pro".
2. Delete the sample code, paste the whole ready copy, and press **Save** (Ctrl+S).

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
   After changing the code later, use **Deploy → Manage deployments → Edit → Version: New version** so the URL
   stays the same.

### 5. Test with a real payment

Pay ₹99 to `amritpanda@famm` from another UPI app or a friend's phone, tap **Email me my key** in the app,
add the reference number and send. Within about 5 minutes the reply arrives; tap **Activate Pro**.

## Handling problems

- Requests the script has handled get the Gmail label **ContextBridge/Pro done**.
- If the payment email isn't found within 6 hours, the buyer is asked to check the number. You can reply by hand.
- To resend a key, remove the label from the request; the script sends the same key again.
- Refunds: there is no automatic revoke; the honor system is intentional for an open source app.
