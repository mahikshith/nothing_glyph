#!/usr/bin/env bash
# Downloads Nothing's Glyph Matrix SDK AAR into app/libs/ (gitignored).
# The SDK licence forbids redistribution, so it is never committed or copied anywhere else.
# Source: https://github.com/Nothing-Developer-Programme/Glyph-Developer-Kit (sdk/). It is the GlyphMatrix kit's
# AAR plus Phone (4b) (Glyph.DEVICE_25131, Common.is25131()); the public API is otherwise the same.
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
dest="$here/app/libs"
name="glyph-matrix-sdk-2.0.aar"
url="https://raw.githubusercontent.com/Nothing-Developer-Programme/Glyph-Developer-Kit/main/sdk/$name"
# The copy DotForge was built and tested against. A different file stops the build, so an SDK update is a choice.
sha="329393019db5f0f987c6245855d13fa273d06756c68829ca0f6ae686ba336da1"
mkdir -p "$dest"
check() { echo "$sha  $1" | sha256sum -c --status; }
if [ -s "$dest/$name" ] && check "$dest/$name"; then echo "$name already present"; exit 0; fi
for i in 1 2 3 4 5; do
  if curl -fsSL --retry 3 -o "$dest/$name.tmp" "$url" && [ -s "$dest/$name.tmp" ]; then
    if ! check "$dest/$name.tmp"; then
      echo "$name from $url is not the expected file (sha256 $(sha256sum "$dest/$name.tmp" | cut -d' ' -f1))" >&2
      rm -f "$dest/$name.tmp"; exit 1
    fi
    mv "$dest/$name.tmp" "$dest/$name"
    echo "Downloaded $name to $dest"
    exit 0
  fi
  echo "attempt $i failed, retrying" >&2; sleep 2
done
echo "Could not download $url" >&2
exit 1
