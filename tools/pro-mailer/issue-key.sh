#!/bin/bash
# Makes a Pro key by hand for an install code, for support cases (for example a buyer who changed phones).
# Usage: tools/pro-mailer/issue-key.sh XXXXX-XXXXX
set -e
CODE=$(echo "$1" | tr 'a-z' 'A-Z')
[[ "$CODE" =~ ^[A-HJ-NP-Z2-9]{5}-[A-HJ-NP-Z2-9]{5}$ ]] || { echo "Usage: $0 XXXXX-XXXXX (the install code shown on the Pro screen)"; exit 1; }
SIG=$(printf 'CB1|%s' "$CODE" | openssl dgst -sha256 -sign "$HOME/.contextbridge-keys/license-private.pem" | base64 -w0 | tr '+/' '-_' | tr -d '=')
echo "Key:  CB1.$SIG"
echo "Link: https://amrit-droid-og.github.io/ContextBridge/activate.html#key=CB1.$SIG"
