#!/usr/bin/env python3
"""Seed metadata for APK sources whose channels come from remote/auth APIs.
Reads docs/data/{dax_tv,yacine_tv,drama_live,alam_aldrama,dw_player,otto_tv,albasha_tv}.json"""
import json, os
if __name__ == '__main__':
    base = os.path.join('docs', 'data')
    for n in ['dax_tv','yacine_tv','drama_live','alam_aldrama','dw_player','otto_tv','albasha_tv']:
        d = json.load(open(os.path.join(base, n + '.json'), encoding='utf-8'))
        print(n, d['counts']['channels'], 'channels,', len(d.get('endpoints', [])), 'endpoints')
