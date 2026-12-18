#!/usr/bin/env python3
import os
UI='app/src/main/java/com/saqoula/tv/ui'
def rd(p): return open(p,encoding='utf-8').read()
print('# verify main')
print('version:', rd('app/build.gradle.kts').split('versionName')[1][:30])
print('settingsHistory:', 'sectionHistory' in rd(UI+'/SettingsScreen.kt'))
print('rememberTvListFocus calls:', sum(rd(UI+'/'+f).count('rememberTvListFocus(') for f in os.listdir(UI) if f.endswith('.kt'))-1)
print('route fixture/weather:', 'trimmed.startsWith("fixture/")' in rd('app/src/main/java/com/saqoula/tv/MainActivity.kt'), 'weather' in rd('app/src/main/java/com/saqoula/tv/MainActivity.kt'))
print('nav return false:', 'if (!entered) return@onPreviewKeyEvent false' in rd(UI+'/TvNavigation.kt'))
print('tvsafe scroll:', 'selfFocused' in rd(UI+'/TvSafe.kt'))
print('faith route:', '"ibtihalat" to "الابتهالات"' in rd(UI+'/FaithShell.kt'))
print('report exists on disk:', os.path.exists('docs/reports/screens-audit-1218.md'))
