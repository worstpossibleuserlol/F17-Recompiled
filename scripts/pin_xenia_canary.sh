#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$BASH_SOURCE")/.." && pwd)"
UPSTREAM="$ROOT/runtime/xeo/xenia-upstream"
PIN="95a5c3ee250f80c3b9d139658649d9ffb6db3eec"

if [[ ! -d "$UPSTREAM/.git" ]]; then
  echo "Xenia Canary checkout is missing; run runtime/xeo/setup.sh first." >&2
  exit 1
fi

# setup.sh may already have applied Xeo's local Android adaptations.
# CI owns this fresh checkout, so discard only those generated working-tree edits
# before switching to the exact upstream source revision.
git -C "$UPSTREAM" reset --hard
git -C "$UPSTREAM" fetch --depth 1 origin "$PIN"
git -C "$UPSTREAM" checkout --detach "$PIN"
git -C "$UPSTREAM" submodule sync --recursive
git -C "$UPSTREAM" submodule update --init --recursive --depth 1

ACTUAL="$(git -C "$UPSTREAM" rev-parse HEAD)"
if [[ "$ACTUAL" != "$PIN" ]]; then
  echo "Xenia Canary revision mismatch: expected $PIN, got $ACTUAL" >&2
  exit 1
fi

echo "Pinned Xenia Canary source: $ACTUAL"
