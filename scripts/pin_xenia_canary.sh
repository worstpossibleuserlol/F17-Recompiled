#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$BASH_SOURCE")/.." && pwd)"
UPSTREAM="$ROOT/runtime/xeo/xenia-upstream"
PIN="95a5c3ee250f80c3b9d139658649d9ffb6db3eec"
REMOTE="https://github.com/xenia-canary/xenia-canary.git"

if [[ ! -e "$UPSTREAM/.git" ]]; then
  if [[ -e "$UPSTREAM" ]]; then
    echo "Refusing to replace unexpected Xenia directory: $UPSTREAM" >&2
    exit 1
  fi
  mkdir -p "$(dirname "$UPSTREAM")"
  git clone --no-checkout "$REMOTE" "$UPSTREAM"
fi

# Xeo Android patches must be built against the exact Xenia gitlink recorded by
# the pinned Xeo commit. Advancing this revision independently breaks APIs.
XEO_PIN="$(git -C "$ROOT/runtime/xeo" ls-tree HEAD xenia-upstream | awk '{print $3}')"
if [[ -z "$XEO_PIN" || "$XEO_PIN" != "$PIN" ]]; then
  echo "Xenia pin does not match Xeo's recorded gitlink: expected $XEO_PIN, configured $PIN" >&2
  exit 1
fi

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
