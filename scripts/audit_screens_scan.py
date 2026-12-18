#!/usr/bin/env python3
# refresh trigger 2
import os, re
ROOT = 'app/src/main/java/com/saqoula/tv'
UI = os.path.join(ROOT, 'ui')
print('# screens scan refresh')
for n in sorted(os.listdir(UI)):
    print(n)
