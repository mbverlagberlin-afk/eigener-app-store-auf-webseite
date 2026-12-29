#!/usr/bin/env python3
"""Legt die fertig gebaute, signierte App als neues Update bereit: python3 oneberlinapps/bereitstellen.py "Was ist neu" """
import hashlib, json, pathlib, re, shutil, sys
hier = pathlib.Path(__file__).parent
gradle = (hier / '../android/app/build.gradle').read_text()
version = re.search(r"'fassung'\) \?: '([\d.]+)'", gradle)[1]
quelle = hier / '../android/app/build/outputs/apk/release/app-release.apk'
shutil.copyfile(quelle, hier / 'OneBerlinApps.apk')
b = quelle.read_bytes()
(hier / 'version.json').write_text(json.dumps({
    'version': version,
    'build': int(re.search(r"'nummer'\) \?: (\d+)", gradle)[1]),
    'apk': f'OneBerlinApps.apk?v={version}',
    'size': len(b),
    'sha256': hashlib.sha256(b).hexdigest(),
    'neu': sys.argv[1:],
}, ensure_ascii=False, indent=2) + '\n')
print('Bereit:', version)
