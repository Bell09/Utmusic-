#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

decode_chunks() {
  local out="$1"
  shift
  local tmp
  tmp="$(mktemp)"
  cat "$@" | tr -d '\n' | base64 -d > "$tmp"
  mv "$tmp" "$out"
  echo "Restored $out ($(wc -c < "$out") bytes)"
}

decode_chunks \
  app/src/main/java/com/usic/player/viewmodel/UsicViewModel.kt \
  patches/chunks/vm_*.b64

decode_chunks \
  app/src/main/java/com/usic/player/data/ytm/InnerTubeParser.kt \
  patches/chunks/parser_*.b64

echo "Done. YTM home feed sources restored."
