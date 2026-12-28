#!/usr/bin/env python3
"""Legt die fertig gebaute, signierte App als neues Update bereit: python3 rundumheld-mobil/update/bereitstellen.py "Was ist neu" """
import hashlib, json, pathlib, re, shutil, sys
hier = pathlib.Path(__file__).parent
gradle = (hier / '../android/app/build.gradle').read_text()
version = re.search(r"def version = '([\d.]+)'", gradle)[1]
quelle = hier / '../android/app/build/outputs/apk/release/app-release.apk'
quelle = pathlib.Path(sys.argv.pop(1)) if len(sys.argv) > 1 and sys.argv[1].endswith('.apk') else quelle
b = quelle.read_bytes()
shutil.copyfile(quelle, hier / 'RundumheldMobil.apk')
(hier / 'version.json').write_text(json.dumps({
    'version': version, 'build': int(re.search(r"'nummer'\) \?: (\d+)", gradle)[1]), 'apk': f'RundumheldMobil.apk?v={version}',
    'size': len(b), 'sha256': hashlib.sha256(b).hexdigest(), 'neu': sys.argv[1:]}, ensure_ascii=False, indent=2) + '\n')
print('Bereit:', version)
