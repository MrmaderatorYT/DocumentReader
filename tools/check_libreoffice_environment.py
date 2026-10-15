#!/usr/bin/env python3
"""Read-only preflight for the planned LibreOfficeKit Android source build."""

import argparse
import os
from pathlib import Path
import shutil
import sys


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--work-dir", type=Path, default=Path.cwd())
    parser.add_argument("--sdk", type=Path, default=Path(os.environ.get(
        "ANDROID_SDK_ROOT", str(Path.home() / "Library/Android/sdk"))))
    parser.add_argument("--disk-budget-gib", type=int, default=30,
                        help="Planning budget, not an upstream guaranteed minimum (default: 30 GiB)")
    args = parser.parse_args()
    if args.disk_budget_gib <= 0:
        parser.error("--disk-budget-gib must be positive")
    work = args.work_dir.expanduser().resolve()
    if not work.is_dir():
        parser.error("--work-dir must be an existing directory")
    failures = []
    free = shutil.disk_usage(work).free / 1024 ** 3
    print(f"Build directory: {work}")
    print(f"Free disk: {free:.1f} GiB; planning budget: {args.disk_budget_gib} GiB")
    if free < args.disk_budget_gib:
        failures.append("Insufficient disk for the chosen source-build planning budget")
    for name, candidates in {
        "git": ["git"], "GNU Make": ["gmake", "make"],
        "autoconf": ["autoconf"], "automake": ["automake"],
        "aclocal": ["aclocal"], "pkg-config": ["pkg-config"],
    }.items():
        found = next((shutil.which(c) for c in candidates if shutil.which(c)), None)
        print(f"{name}: {found or 'MISSING'}")
        if not found:
            failures.append(f"Missing build tool: {name}")
    sdk = args.sdk.expanduser().resolve()
    print(f"Android SDK: {sdk}")
    ndks = sdk / "ndk"
    installed = sorted(p.name for p in ndks.iterdir() if p.is_dir()) if ndks.is_dir() else []
    print(f"Installed NDKs: {', '.join(installed) or 'NONE'}")
    if not installed:
        failures.append("Android NDK not found")
    print("NDK/API compatibility must be checked against the pinned LibreOffice source revision.")
    if failures:
        for failure in failures:
            print(f"BLOCKED: {failure}")
        print("No files were downloaded or modified.")
        return 1
    print("Preflight passed. This does not confirm LibreOffice builds or renders correctly.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
