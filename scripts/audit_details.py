#!/usr/bin/env python3
import os, re

ROOT = 'app/src/main/java/com/saqoula/tv'
UI = os.path.join(ROOT, 'ui')
files = [os.path.join(UI, n) for n in sorted(os.listdir(UI)) if n.endswith('.kt')]

print('# Screens audit details')
print()
print('## grep: ميت / ميتة / dead')
for base in (ROOT, 'app/src/main/res'):
    for dp, dn, fn in os.walk(base):
        for f in fn:
            p = os.path.join(dp, f)
            try:
                text = open(p, encoding='utf-8').read()
            except Exception:
                continue
            for i, line in enumerate(text.splitlines(), 1):
                if ('ميت' in line or 'dead' in line.lower() or 'DEAD' in line) and not line.strip().startswith('*') and not line.strip().startswith('//'):
                    print(f'- {p.replace(ROOT+"/","")}:{i}: {line.strip()[:160]}')

print()
print('## grep: dash/null/unknown placeholders in UI strings')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    for i, line in enumerate(text.splitlines(), 1):
        s = line.strip()
        if s.startswith('//') or s.startswith('*'):
            continue
        if re.search(r'(\?:\s*"[—\-]"|text\s*=\s*"[—\-]"|=\s*"[—\-]"\s*$|"null"|"غير معروف"|"غير متاح"|"لم يُعلن"|"مش محدد"|"بدون")', line):
            print(f'- {name}:{i}: {s[:170]}')

print()
print('## SettingsScreen structure')
p = os.path.join(UI, 'SettingsScreen.kt')
lines = open(p, encoding='utf-8').read().splitlines()
for i, line in enumerate(lines, 1):
    if re.search(r'BackHandler|showPrayer|sectionId|SECTIONS|onBack\(|onBack =|show[A-Z]\w*\s*(by|:)?|var .*by remember|onClick|onSelect|Dialog|AlertDialog', line):
        print(f'- L{i}: {line.strip()[:170]}')

print()
print('## About / Weather / MatchDetails / HomeSetup structure')
for name in ['AboutScreen.kt', 'WeatherDetailScreen.kt', 'MatchDetailsScreen.kt', 'HomeSetupScreen.kt', 'ArticleScreen.kt', 'MatchExtras.kt', 'StandingsScreen.kt', 'TopScorersScreen.kt']:
    p = os.path.join(UI, name)
    if not os.path.exists(p):
        continue
    print(f'### {name}')
    lines = open(p, encoding='utf-8').read().splitlines()
    hits = 0
    for i, line in enumerate(lines, 1):
        s = line.strip()
        if s.startswith('//') or s.startswith('*'):
            continue
        if re.search(r'LazyColumn|verticalScroll|TvSafeScroll|Column\(|Row\(|Box\(|clickable|height\(|Spacer|fun \w+|BackHandler|TextOverflow\.Ellipsis|rememberScrollState|focusRequester|focusable|weight\(', line):
            if hits < 45:
                print(f'- L{i}: {s[:140]}')
            hits += 1
    print(f'  (total matching lines: {hits})')

print()
print('## ChannelWatchRow / ChannelsScreen strings (status/error/dead)')
for name in ['ChannelWatchRow.kt', 'ChannelsScreen.kt', 'TvPlayerScreen.kt', 'HomeAppsRow.kt']:
    p = os.path.join(UI, name)
    if not os.path.exists(p):
        continue
    print(f'### {name}')
    lines = open(p, encoding='utf-8').read().splitlines()
    hits = 0
    for i, line in enumerate(lines, 1):
        s = line.strip()
        if s.startswith('//') or s.startswith('*'):
            continue
        if re.search(r'"[^"]*(ميت|شغال|مش شغال|مغل|خطأ|فشل|متوقف|لأ|لا يوجد|غير متاح)[^"]*"', line) and hits < 35:
            print(f'- L{i}: {s[:160]}')
            hits += 1

print()
print('## All files: functions + top-level composable signatures')
for p in files:
    name = os.path.basename(p)
    text = open(p, encoding='utf-8').read()
    fns = re.findall(r'(?:internal |private )?fun\s+(\w+)\s*\(', text)
    if fns:
        print(f'- {name}: {", ".join(fns[:25])}')
