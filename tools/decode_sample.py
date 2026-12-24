from pathlib import Path
import base64, zlib, json
p = Path(r'E:\StackView\docs\samples\yiciyuan-74.json')
raw = p.read_bytes()
dec = base64.b64decode(raw, validate=True)
try:
    out = zlib.decompress(dec)
except Exception as e:
    print('zlib err', e)
    out = zlib.decompress(dec, 16 + zlib.MAX_WBITS)
print('decompressed len', len(out))
print('head bytes', out[:80])
outpath = Path(r'E:\StackView\docs\samples\yiciyuan-74.decoded.json')
outpath.write_bytes(out)
print('saved', outpath, len(out))
try:
    data = json.loads(out)
    print('json type', type(data).__name__)
    if isinstance(data, dict):
        print('keys', list(data.keys())[:40])
    elif isinstance(data, list):
        print('list len', len(data))
        print('first keys', list(data[0].keys())[:40] if data and isinstance(data[0], dict) else data[:1])
except Exception as e:
    print('json err', repr(e))
    print('text', out[:400])
