#!/usr/bin/env python3
"""Offline sanity check without Minecraft on the classpath.
Runs javac over src/main/java and reports:
  SYNTAX  - parse errors
  PROJECT - references to project classes/members that do not exist
Errors caused by missing Minecraft/NeoForge/third-party classes are filtered out.
Member lookups are only checked on project classes whose whole supertype chain is
inside the project (otherwise the member may be inherited from Minecraft).
Usage: python3 tools/check.py [path-regex-filter]
"""
import os, re, subprocess, sys, tempfile
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = os.path.join(root, 'src/main/java')
files = []
for d, _, fs in os.walk(src):
    files += [os.path.join(d, f) for f in fs if f.endswith('.java')]
own = {}  # simple name -> list of supertypes (simple)
decl = re.compile(r'\b(class|interface|enum|record)\s+(\w+)(?:<[^{]*?>)?(?:\s*\([^)]*\))?\s*((?:extends|implements)[^{]*)?\{', re.S)
for f in files:
    t = open(f, encoding='utf-8', errors='replace').read()
    t = re.sub(r'//.*', '', t); t = re.sub(r'/\*.*?\*/', '', t, flags=re.S); t = re.sub(r'"(?:\\.|[^"\\])*"', '""', t)
    for m in decl.finditer(t):
        kind, name, sup = m.group(1), m.group(2), m.group(3) or ''
        sup = re.sub(r'<[^<>]*(<[^<>]*>[^<>]*)*>', '', sup)
        names = [s.strip().split('.')[-1] for s in re.split(r'extends|implements|,', sup) if s.strip()]
        own.setdefault(name, set()).update(names)
        if kind == 'enum' or kind == 'record':
            own[name].add('__builtin__')
memo = {}
JDK_PURE = {'Comparable','Runnable','Iterable','Supplier','Consumer','Function','Predicate','BiConsumer','BiFunction','AutoCloseable','Closeable','Cloneable','Serializable','Iterator','Callable','Exception','RuntimeException','IllegalStateException','Object','Record','Enum','Thread'}
def pure(n, seen=()):
    if n in memo: return memo[n]
    if n not in own: return n in JDK_PURE
    ok = True
    for s in own[n]:
        if s == '__builtin__': continue
        if s in seen or not pure(s, seen + (n,)): ok = False; break
    memo[n] = ok
    return ok
with tempfile.TemporaryDirectory() as tmp:
    lst = os.path.join(tmp, 'files.txt'); open(lst, 'w').write('\n'.join(files))
    p = subprocess.run(['javac', '-proc:none', '-implicit:none', '-Xmaxerrs', '10000000', '-nowarn', '-encoding', 'UTF-8', '-d', os.path.join(tmp, 'c'), '@' + lst], cwd=root, capture_output=True, text=True)
    log = p.stdout + p.stderr
crash = 'An exception has occurred in the compiler' in log
blocks = []; cur = None
for line in log.split('\n'):
    if re.match(r'^/?\S+\.java:\d+: error:', line):
        if cur: blocks.append(cur)
        cur = [line]
    elif cur is not None and not line.startswith('Picked up'):
        cur.append(line)
if cur: blocks.append(cur)
flt = sys.argv[1] if len(sys.argv) > 1 else ''
syn = re.compile(r"error: (.*expected$|illegal start|reached end of file|not a statement|unclosed|class, interface, enum, or record expected|illegal character|'else' without 'if'|orphaned|malformed|invalid method declaration|repeated modifier|illegal combination)")
out = []
for b in blocks:
    head = b[0]; text = '\n'.join(b)
    if flt and not re.search(flt, head): continue
    if syn.search(head): out.append(('SYNTAX', text)); continue
    sym = re.search(r'symbol:\s+(class|interface|method|variable|constructor|enum)?\s*(\w+)', text)
    loc = re.search(r'location: (?:class|interface|enum|record) ([\w.]+)', text)
    locvar = re.search(r'location: variable \w+ of type ([\w.<>?, ]+)', text)
    if 'cannot find symbol' in head:
        if re.search(r'location: package dev\.penguteams', text):
            out.append(('PROJECT', text)); continue
        if sym and sym.group(1) in ('class', 'interface', 'enum'):
            continue  # unresolved type name: external or genuinely missing (missing own types surface via imports)
        if sym and sym.group(1) == 'variable' and loc and not pure(loc.group(1).split('.')[-1]):
            continue
        if sym and sym.group(1) == 'variable':
            fpath = head.split(':')[0]
            try: srcs = open(os.path.join(root, fpath), encoding='utf-8', errors='replace').read()
            except OSError: srcs = ''
            n = re.escape(sym.group(2))
            if re.search(r'^import (static )?(?!dev\.penguteams)[\w.]+\.' + n + r'(\.\w+|\.\*)?;', srcs, re.M) or re.search(r'^import (?!dev\.penguteams)[\w.]+\.\*;', srcs, re.M):
                continue
            if n[0].isupper() and not re.search(r'\b' + n + r'\b\s*(=|;|,|\))', srcs.split(sym.group(2),1)[0] if False else ''):
                if sym.group(2) not in own and sym.group(2)[0].isupper() and not sym.group(2).isupper():
                    continue
        target = (loc.group(1) if loc else (locvar.group(1) if locvar else '')).split('<')[0].split('.')[-1]
        if target and pure(target):
            out.append(('PROJECT', text))
        continue
    if 'is not abstract and does not override' in head:
        m = re.search(r'error: (\w+) is not abstract.*in (\w+)$', head)
        if m and pure(m.group(1)): out.append(('PROJECT', text))
        continue
    if re.search(r'cannot be applied to given types|no suitable (method|constructor)|has private access|is already defined|incompatible types', head):
        if re.search(r'\bdev\.penguteams|\b(' + '|'.join(re.escape(n) for n in own if pure(n)) + r')\b', text) and not re.search(r'error: incompatible types: .*(cannot be converted|bad type)', head):
            out.append(('PROJECT', text))
for k, t in out:
    print('[' + k + '] ' + t.replace(root + '/', '').strip()); print()
if crash: print('!! javac crashed during analysis (often switch-expression block `yield` with unresolved types); results are incomplete')
print('== %d syntax, %d project-internal problems (%d raw javac errors, %d files)' % (sum(1 for k, _ in out if k == 'SYNTAX'), sum(1 for k, _ in out if k == 'PROJECT'), len(blocks), len(files)))
