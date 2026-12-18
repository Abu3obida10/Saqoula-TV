#!/usr/bin/env python3
import os, re, json

ROOT = 'app/src/main/java/com/saqoula/tv'
UI = os.path.join(ROOT, 'ui')

files = []
for base in (UI, ROOT):
    for name in sorted(os.listdir(base)):
        p = os.path.join(base, name)
        if os.path.isfile(p) and name.endswith('.kt'):
            files.append(p)

PLACEHOLDERS = ['قناة ميتة', 'قناة ميت', 'ميتة', 'لم يُعلن', 'لم يعلن', 'غير معروف', '—', 'null"', 'قريباً', 'غير متاح', 'لا يوجد', 'مفيش']

def find_lines(text, pattern):
    out = []
    for i, line in enumerate(text.splitlines(), 1):
        if re.search(pattern, line):
            out.append((i, line.strip()[:180]))
    return out

print('# Screens audit scan')
print()
print('## Summary table')
print('| File | lines | BackHandler | FocusRequester | requestFocus | LazyColumn | LazyRow | verticalScroll | focusable( | clickable | Ellipsis | empty clickable | Spacer.weight |')
print('|---|---|---|---|---|---|---|---|---|---|---|---|---|')

stats = {}
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    s = {
        'lines': len(text.splitlines()),
        'back': len(find_lines(text, r'BackHandler')),
        'fr': len(find_lines(text, r'FocusRequester')),
        'req': len(find_lines(text, r'requestFocus')),
        'lazycol': len(find_lines(text, r'LazyColumn\(')),
        'lazyrow': len(find_lines(text, r'LazyRow\(')),
        'vscroll': len(find_lines(text, r'verticalScroll\(')),
        'focusable': len(find_lines(text, r'\.focusable\(')),
        'clickable': len(find_lines(text, r'\.clickable\(')),
        'ellipsis': len(find_lines(text, r'TextOverflow\.Ellipsis')),
        'emptyclick': len(find_lines(text, r'(clickable|onClick|onAction|onOpen|onPlay)\s*(=\s*)?\{\s*\}')),
        'spacerw': len(find_lines(text, r'Spacer\([^)]*weight')),
    }
    stats[name] = s
    print('| {name} | {lines} | {back} | {fr} | {req} | {lazycol} | {lazyrow} | {vscroll} | {focusable} | {clickable} | {ellipsis} | {emptyclick} | {spacerw} |'.format(name=name, **s))

print()
print('## Placeholder / bad text occurrences (code and strings)')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    lines = text.splitlines()
    hits = []
    for i, line in enumerate(lines, 1):
        if '//' in line and line.strip().startswith('//'):
            continue
        for ph in PLACEHOLDERS:
            if ph in line:
                hits.append((i, ph, line.strip()[:200]))
                break
    if hits:
        print(f'### {name}')
        for i, ph, l in hits[:40]:
            print(f'- L{i} [{ph}] {l}')

print()
print('## Files with both verticalScroll and LazyColumn/LazyRow')
for p in files:
    text = open(p, encoding='utf-8').read()
    if 'verticalScroll(' in text and ('LazyColumn(' in text or 'LazyRow(' in text):
        print(f'- {os.path.basename(p)}')

print()
print('## Focus / key handling per file (non-comment lines)')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    lines = text.splitlines()
    hits = []
    for i, line in enumerate(lines, 1):
        if line.strip().startswith('//'):
            continue
        if re.search(r'focusRequester|requestFocus|FocusRequester|onPreviewKeyEvent|onKeyEvent|focusProperties|focusGroup|focusRestorer', line):
            hits.append(f'L{i}: {line.strip()[:160]}')
    if hits:
        print(f'### {name}')
        for h in hits[:30]:
            print('- ' + h)

print()
print('## Empty / suspicious handlers')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    lines = text.splitlines()
    hits = []
    for i, line in enumerate(lines, 1):
        if re.search(r'(clickable|onClick|onAction|onOpen|onPlay|onSelect|onBack|onRefresh)\s*(=\s*)?(\{[^{}]*\})', line):
            content = line.strip()
            if re.search(r'\{\s*(//.*)?\s*\}', line):
                hits.append(f'L{i}: {line.strip()[:180]}')
    if hits:
        print(f'### {name}')
        for h in hits[:30]:
            print('- ' + h)

print()
print('## Big fixed heights / spacers (>=80dp) and weight spacers')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    lines = text.splitlines()
    hits = []
    for i, line in enumerate(lines, 1):
        m = re.search(r'height\((\d+(?:\.\d+)?)\.dp\)', line)
        if m and float(m.group(1)) >= 80:
            hits.append(f'L{i}: {line.strip()[:160]}')
        if re.search(r'Spacer\(Modifier\.weight\(', line):
            hits.append(f'L{i} [weight spacer]: {line.strip()[:160]}')
    if hits:
        print(f'### {name}')
        for h in hits[:25]:
            print('- ' + h)

print()
print('## Screen composables and their BackHandler')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    funs = re.findall(r'fun\s+(\w*Screen\w*)\s*\(', text)
    if funs:
        print(f'- {name}: {", ".join(funs)} | BackHandler={text.count("BackHandler")}')

print()
print('## clickable lines without enabled/focusable near (file counts)')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    lines = text.splitlines()
    hits = []
    for i, line in enumerate(lines, 1):
        if '.clickable' in line:
            hits.append(f'L{i}: {line.strip()[:150]}')
    if hits:
        print(f'### {name} ({len(hits)})')
        for h in hits[:12]:
            print('- ' + h)

print()
print('## All Text() string literals with dash/null/unknown/empty markers')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    for i, line in enumerate(text.splitlines(), 1):
        if ('Text(' in line or 'text =' in line) and any(k in line for k in ['"—"', '"— "', 'null', 'غير معروف']):
            print(f'- {name}:L{i}: {line.strip()[:170]}')
