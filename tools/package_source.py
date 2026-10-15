# SPDX-License-Identifier: GPL-3.0-only
"""Package project sources and build inputs, excluding private/local build state."""
from pathlib import Path
import zipfile

project = Path(__file__).resolve().parents[1]
output = project / 'dist/DocumentReader-1.1-source.zip'
output.parent.mkdir(exist_ok=True)
root_files = ['LICENSE', 'COPYING.md', 'README.md', 'build.gradle', 'settings.gradle',
              'gradle.properties', 'gradlew', 'gradlew.bat', 'app/build.gradle', 'app/proguard-rules.pro']
files = [project / name for name in root_files]
for directory in ['gradle', 'app/src', 'app/schemas', 'tools']:
    files.extend(p for p in (project / directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files.extend(p for p in (project / 'docs').iterdir() if p.is_file() and p.suffix in ['.md', '.txt', '.xml'])
temporary = output.with_suffix('.zip.partial')
with zipfile.ZipFile(temporary, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=1) as archive:
    for file in sorted(set(files)):
        if file.exists():
            archive.write(file, 'DocumentReader/' + str(file.relative_to(project)))
temporary.replace(output)
print(output)
