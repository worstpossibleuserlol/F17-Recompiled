#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$BASH_SOURCE")/.." && pwd)"
UPSTREAM="$ROOT/runtime/xeo/xenia-upstream"
PIN="8e45fedec3bcd03c80544721d2be8cff2bb86d6c"
REMOTE="https://github.com/xenia-canary/xenia-canary.git"

if [[ ! -e "$UPSTREAM/.git" ]]; then
  if [[ -e "$UPSTREAM" ]]; then
    echo "Refusing to replace unexpected Xenia directory: $UPSTREAM" >&2
    exit 1
  fi
  mkdir -p "$(dirname "$UPSTREAM")"
  git clone --no-checkout "$REMOTE" "$UPSTREAM"
fi

# Xeo's setup script may have copied Android-specific edits into this checkout.
# CI owns this workspace; discard only generated working-tree changes before pinning.
if git -C "$UPSTREAM" rev-parse --verify HEAD >/dev/null 2>&1; then
  git -C "$UPSTREAM" reset --hard
fi

git -C "$UPSTREAM" fetch --depth 1 origin "$PIN"
git -C "$UPSTREAM" checkout --detach "$PIN"

ACTUAL="$(git -C "$UPSTREAM" rev-parse HEAD)"
if [[ "$ACTUAL" != "$PIN" ]]; then
  echo "Xenia Canary revision mismatch: expected $PIN, got $ACTUAL" >&2
  exit 1
fi

echo "Pinned Xenia Canary source: $ACTUAL"
