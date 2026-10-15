#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Reproduce pinned, source-built LibreOfficeKit runtime inputs (no APK code/resources)."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

project = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--archive-dir', type=Path, required=True)
args = parser.parse_args()
manifest = json.loads((project / 'app/src/main/assets/libreoffice-licenses/runtime-manifest.json').read_text())
for index, item in enumerate(manifest['files']):
    archive = args.archive_dir / item['archive']
    with archive.open('rb') as stream:
        digest = hashlib.file_digest(stream, 'sha256').hexdigest()
    if digest != item['sha256']:
        raise SystemExit('Checksum mismatch: ' + str(archive))
    with zipfile.ZipFile(archive) as data:
        for name in data.namelist():
            if name.endswith('/'):
                continue
            if '..' in Path(name).parts:
                raise SystemExit('Invalid archive path')
            if name.startswith('lib/') and name.endswith('.so'):
                target = project / 'app/src/main/jniLibs' / name[4:]
            elif index == 0 and name.startswith(('assets/program/', 'assets/share/', 'assets/unpack/')):
                target = project / 'app/src/main' / name
            else:
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data.read(name))
    print('Verified and extracted', item['archive'])
print('Source archive and licenses: see libreoffice-licenses/runtime-manifest.json and docs/OFFICE_ENGINE.md')
