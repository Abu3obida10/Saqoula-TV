#!/usr/bin/env python3
"""Ostora TV: seed metadata lives in docs/data/ostora_tv.json (see docs/OSTORA-TV.md)."""
import json, os
if __name__ == '__main__':
    p = os.path.join('docs', 'data', 'ostora_tv.json')
    d = json.load(open(p, encoding='utf-8'))
    print('Ostora TV:', d['counts']['channels'], 'channels,', len(d.get('endpoints', [])), 'endpoints')
