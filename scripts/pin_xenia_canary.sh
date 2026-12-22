#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$BASH_SOURCE")/.." && pwd)"
UPSTREAM="$ROOT/runtime/xeo/xenia-upstream"
PIN="67cdaad18d464e744496835d064ff528f34e8b81"
REMOTE="https://github.com/xenia-canary/xenia-canary.git"

if [[ ! -e "$UPSTREAM/.git" ]]; then
  if [[ -e "$UPSTREAM" ]]; then
    echo "Refusing to replace unexpected Xenia directory: $UPSTREAM" >&2
    exit 1
  fi
  mkdir -p "$(dirname "$UPSTREAM")"
  git clone --no-checkout "$REMOTE" "$UPSTREAM"
fi

# Xeo's August 2026 gitlink points to a revision without an ARM64 PPC JIT.
# Upgrade that known stale pin to the reviewed Xenia Canary ARM64 backend commit.
XEO_RECORDED_PIN="$(git -C "$ROOT/runtime/xeo" ls-tree HEAD xenia-upstream | awk '{print $3}')"
EXPECTED_XEO_PIN="95a5c3ee250f80c3b9d139658649d9ffb6db3eec"
if [[ "$XEO_RECORDED_PIN" != "$EXPECTED_XEO_PIN" ]]; then
  echo "Unexpected Xeo Xenia gitlink: expected $EXPECTED_XEO_PIN, got $XEO_RECORDED_PIN" >&2
  exit 1
fi
echo "Upgrading stale Xeo Xenia gitlink ($XEO_RECORDED_PIN) to ARM64-capable pin $PIN"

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
