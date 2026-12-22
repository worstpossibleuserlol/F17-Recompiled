#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$BASH_SOURCE")/.." && pwd)"
UPSTREAM="$ROOT/runtime/xeo/xenia-upstream"
PIN="67cdaad18d464e744496835d064ff528f34e8b81"
REMOTE="https://github.com/xenia-canary/xenia-canary.git"

# Initialize a clean repository directly at the reviewed commit. Avoid first
# checking out Xeo's stale shallow gitlink and then mutating its shallow file
# during a second fetch (Git can report "shallow file has changed since we read it").
if [[ -d "$UPSTREAM" && ! -e "$UPSTREAM/.git" ]]; then
  if ! rmdir "$UPSTREAM" 2>/dev/null; then
    echo "Refusing to replace non-empty Xenia directory without Git metadata: $UPSTREAM" >&2
    exit 1
  fi
fi
if [[ ! -e "$UPSTREAM/.git" ]]; then
  mkdir -p "$UPSTREAM"
  git -C "$UPSTREAM" init
  git -C "$UPSTREAM" remote add origin "$REMOTE"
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

CURRENT="$(git -C "$UPSTREAM" rev-parse --verify HEAD 2>/dev/null || true)"
if [[ "$CURRENT" != "$PIN" ]]; then
  git -C "$UPSTREAM" fetch --depth 1 origin "$PIN"
  git -C "$UPSTREAM" checkout --detach "$PIN"
fi

ACTUAL="$(git -C "$UPSTREAM" rev-parse HEAD)"
if [[ "$ACTUAL" != "$PIN" ]]; then
  echo "Xenia Canary revision mismatch: expected $PIN, got $ACTUAL" >&2
  exit 1
fi

echo "Pinned Xenia Canary source: $ACTUAL"
