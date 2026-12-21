#!/usr/bin/env python3
"""Check string XML, duplicates and argument position/type parity; AAPT/lint are still required."""
from collections import Counter
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent / 'app/src/main/res'
PAT = re.compile(r'%(?!%)(?:(\d+)\$)?[-#+ 0,(<]*\d*(?:\.\d+)?([a-zA-Z])')

def arguments(text):
    result = {}
    for i, m in enumerate(PAT.finditer(text), 1):
        pos = int(m.group(1) or i)
        typ = m.group(2)
        if pos in result and result[pos] != typ:
            raise ValueError(f'inconsistent type for argument {pos}')
        result[pos] = typ
    matches = list(PAT.finditer(text))
    if len(matches) > 1 and any(m.group(1) is None for m in matches):
        raise ValueError('multiple format arguments must be positional')
    return result

def read(path):
    root = ET.parse(path).getroot()
    strings = [e for e in root if e.tag == 'string']
    names = [e.get('name') for e in strings]
    duplicate = [n for n, c in Counter(names).items() if c > 1]
    if duplicate:
        raise ValueError(f'{path}: duplicate names {duplicate}')
    return {e.get('name'): ''.join(e.itertext()) for e in strings}

try:
    base = read(ROOT / 'values/strings.xml')
    for path in sorted(ROOT.glob('values*/strings.xml')):
        current = read(path)
        missing = base.keys() - current.keys()
        if missing:
            raise ValueError(f'{path}: missing keys: {sorted(missing)}')
        for key, text in current.items():
            if key in base and arguments(text) != arguments(base[key]):
                raise ValueError(f'{path}: format arguments differ for {key}')
        print(path.parent.name, 'OK', len(current), 'strings')
except (ValueError, ET.ParseError) as e:
    print(e, file=sys.stderr)
    sys.exit(1)
