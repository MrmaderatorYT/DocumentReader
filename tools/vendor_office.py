# SPDX-License-Identifier: GPL-3.0-only
"""Reproduce the selected offline Office bundle from checksum-pinned npm tarballs.

Archive downloads are intentionally separate from Android builds. Supply the
archives listed in office/vendor-manifest.json using --archive-dir.
The proprietary binary-PPT runtime is never extracted.
"""
import argparse
import hashlib
import json
from pathlib import Path
import tarfile

project = Path(__file__).resolve().parents[1]
assets = project / 'app/src/main/assets/office'
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--archive-dir', type=Path, required=True)
args = parser.parse_args()
manifest = json.loads((assets / 'vendor-manifest.json').read_text())
for item in manifest['archives']:
    archive = args.archive_dir / item['archive']
    if hashlib.sha256(archive.read_bytes()).hexdigest() != item['sha256']:
        raise SystemExit(f'Checksum mismatch: {archive.name}')
    with tarfile.open(archive) as tar:
        for member in tar.getmembers():
            if not member.isfile():
                continue
            filename = Path(member.name).name.lower()
            if filename.startswith(('license', 'notice', 'copying')) and item['name'] != '@file-viewer/web-full':
                relative = Path(member.name).relative_to('package')
                if '..' in relative.parts:
                    raise SystemExit('Unsafe package path')
                output = assets / 'licenses' / archive.stem / relative
                output.parent.mkdir(parents=True, exist_ok=True)
                output.write_bytes(tar.extractfile(member).read())
        for source, target in item.get('files', {}).items():
            output = assets / 'vendor' / target
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_bytes(tar.extractfile(source).read())

word = assets / 'vendor/renderers/word.iife.js'
source = word.read_text()
needle = 'od=null,sd=()=>od'
if source.count(needle) != 1:
    raise SystemExit('Upstream RTF loader changed; review before patching')
word.write_text(source.replace(needle, 'od=()=>Promise.resolve({RTFJS:globalThis.RTFJS}),sd=()=>od'))
sheet = assets / 'vendor/renderers/spreadsheet.iife.js'
source = sheet.read_text()
translations = {'暂无数据':'Немає даних','加载中...':'Завантажуємо…','复制':'Копіювати','剪切':'Вирізати','粘贴':'Вставити','隐藏':'Приховати','显示':'Показати','取消固定':'Відкріпити','左固定':'Закріпити ліворуч','右固定':'Закріпити праворуч','恢复默认':'Відновити','清空选中内容':'Очистити вибране','请输入数字类型':'Введіть число','只允许输入数字':'Введіть число','合并单元格不能填充':'Комірки об’єднані','合并单元格不能复制':'Комірки об’єднані','合并单元格不能粘贴':'Комірки об’єднані'}
for old, new in translations.items():
    source = source.replace(json.dumps(old, ensure_ascii=False), json.dumps(new, ensure_ascii=False))
sheet.write_text(source)
print('Offline Office assets reproduced. Proprietary PPT runtime excluded.')

# Keep one explicitly sized row from being applied to every row in its window.
for relative, old, new in [
    ('renderers/spreadsheet.iife.js', 'return i.length===1?i[0]:i.length?i:t', 'return i.length?i:t'),
    ('vendor/xlsx/sheet.worker.js', 'return a.length===1?a[0]:a.length?a:t', 'return a.length?a:t'),
]:
    file = assets / 'vendor' / relative
    source = file.read_text()
    if source.count(old) != 1:
        raise SystemExit('Upstream row-height handling changed; review before patching')
    file.write_text(source.replace(old, new))
