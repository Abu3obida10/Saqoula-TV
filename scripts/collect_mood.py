#!/usr/bin/env python3
"""Mood TV: seed metadata lives in docs/data/mood_tv.json (see docs/MOOD-TV.md)."""
import json, os
if __name__ == '__main__':
    p = os.path.join('docs', 'data', 'mood_tv.json')
    d = json.load(open(p, encoding='utf-8'))
    print('Mood TV:', d['counts']['channels'], 'channels,', len(d.get('endpoints', [])), 'endpoints')
