#!/bin/bash
# Makes a ready-to-paste copy of Code.gs with the license private key filled in.
# The copy goes next to the key (outside the repo). Never commit it or share it.
set -e
KEYS="$HOME/.contextbridge-keys"
OUT="$KEYS/ContextBridge-Pro-Code.gs"
KEY=$(grep -v -- '-----' "$KEYS/license-private.pem" | tr -d '\n')
python3 - "$(dirname "$0")/Code.gs" "$OUT" "$KEY" <<'PY'
import sys
src, out, key = sys.argv[1], sys.argv[2], sys.argv[3]
s = open(src).read()
old = "const EMBEDDED_PRIVATE_KEY = ``;"
assert old in s
open(out, "w").write(s.replace(old, "const EMBEDDED_PRIVATE_KEY = `\n" + "\n".join(key[i:i+64] for i in range(0, len(key), 64)) + "\n`;", 1))
PY
chmod 600 "$OUT"
echo "$OUT"
