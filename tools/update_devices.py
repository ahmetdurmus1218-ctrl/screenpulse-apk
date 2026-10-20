#!/usr/bin/env python3
"""Rebuilds app/src/main/assets/devices.tsv.gz (model code -> brand, marketing name) from
Google Play's public device list, so DeviceIdentity can name phones whose OEM hides the
marketing name from apps (e.g. vivo "V2515" -> "vivo X300").

    curl -o supported_devices.csv https://storage.googleapis.com/play_public/supported_devices.csv
    python3 tools/update_devices.py supported_devices.csv
"""
import csv, gzip, io, os, sys

src = sys.argv[1]
raw = open(src, 'rb').read()
text = raw.decode('utf-16') if raw[:2] in (b'\xff\xfe', b'\xfe\xff') else raw.decode('utf-8-sig')
entries = {}
for r in csv.DictReader(io.StringIO(text)):
    model, brand, name = r['Model'].strip(), r['Retail Branding'].strip(), r['Marketing Name'].strip()
    if not model or not name or name.lower() == model.lower():
        continue
    if any(c in model + brand + name for c in '\t\n'):
        continue
    entries.setdefault(model.lower(), (brand, name))
out = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'assets', 'devices.tsv.gz')
data = ''.join(f'{k}\t{b}\t{n}\n' for k, (b, n) in sorted(entries.items())).encode('utf-8')
with gzip.open(out, 'wb', compresslevel=9) as f:
    f.write(data)
print(len(entries), 'devices ->', out)
