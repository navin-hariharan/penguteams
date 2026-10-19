#!/usr/bin/env python3
"""Merge lang-src/*.json into en_us.json and at-parts/*.cfg into META-INF/accesstransformer.cfg."""
import glob, json, os
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
lang = {}
for f in sorted(glob.glob(os.path.join(root, 'lang-src', '*.json'))):
    lang.update(json.load(open(f, encoding='utf-8')))
json.dump(dict(sorted(lang.items())), open(os.path.join(root, 'src/main/resources/assets/penguteams/lang/en_us.json'), 'w', encoding='utf-8'), indent=2, ensure_ascii=False)
lines = set()
for f in glob.glob(os.path.join(root, 'at-parts', '*.cfg')):
    lines |= {l.strip() for l in open(f) if l.strip() and not l.strip().startswith('#')}
open(os.path.join(root, 'src/main/resources/META-INF/accesstransformer.cfg'), 'w').write('# Generated from at-parts/*.cfg\n' + '\n'.join(sorted(lines)) + '\n')
print(len(lang), 'lang keys,', len(lines), 'AT lines')
