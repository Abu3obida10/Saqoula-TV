#!/usr/bin/env python3
"""Alostora Player: seed metadata lives in docs/data/alostora_player.json (see docs/ALOSTORA-PLAYER.md)."""
import json, os
if __name__ == '__main__':
    p = os.path.join('docs', 'data', 'alostora_player.json')
    d = json.load(open(p, encoding='utf-8'))
    print('Alostora Player:', d['counts']['channels'], 'channels,', len(d.get('endpoints', [])), 'endpoints')
