#!/usr/bin/env python3
"""Avoid shallow and parallel Xenia submodule fetch races in the pinned Xeo tree."""
from __future__ import annotations

import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
setup = root / "runtime" / "xeo" / "setup.sh"
old = "submodule update --init --recursive --depth 1"
new = "submodule update --init --recursive --depth 1 --jobs 1"

if not setup.is_file():
    print(f"Xeo setup script not found: {setup}", file=sys.stderr)
    raise SystemExit(1)

text = setup.read_text(encoding="utf-8")
if new in text:
    print("Xeo submodule setup already uses serialized full-history fetches.")
    raise SystemExit(0)

if text.count(old) != 1:
    print("Unexpected Xeo setup.sh submodule command; refusing an unverified edit.", file=sys.stderr)
    raise SystemExit(1)

updated = text.replace(old, new, 1)
temporary = setup.with_suffix(".sh.tmp")
temporary.write_text(updated, encoding="utf-8")
temporary.replace(setup)
print("Xeo submodules configured for serialized shallow checkout.")
