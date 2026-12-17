import json, re, sys, os, datetime as dt

BASE='docs/data/'
up_obj=json.load(open(BASE+'fixtures_upcoming.json'))
fx_obj=json.load(open(BASE+'fixtures.json'))
reg=json.load(open(BASE+'channels.json'))['channels']
reg_by_id={c['channel_id']:c for c in reg}
LF_BY_GAME=json.loads(r'''{
 "4789396": ["Thmanyah App", "Thmanyah Channels"],
 "4789393": ["Thmanyah App", "Thmanyah Channels"],
 "4886669": ["Time Sports", "beIN SPORTS 1", "beIN SPORTS Xtra 1"],
 "4732588": ["STC App", "Starzplay"],
 "4886676": ["beIN SPORTS 1", "beIN SPORTS Xtra 1"],
 "4904316": ["beIN SPORTS 5"],
 "4755309": ["MBC Shahid Sports"],
 "4732586": ["STC App", "Starzplay"],
 "4741949": ["beIN SPORTS 1", "beIN SPORTS 1 EN", "beIN SPORTS Xtra 1"],
 "4750743": ["beIN SPORTS 2"],
 "4886717": ["beIN SPORTS 5"],
 "4732583": ["STC App", "Starzplay"],
 "4755300": ["MBC Shahid Sports"],
 "4755303": ["MBC Shahid Sports"],
 "4755304": ["MBC Shahid Sports"],
 "4755306": ["MBC Shahid Sports"],
 "4741944": ["beIN SPORTS 1", "beIN SPORTS 1 EN", "beIN SPORTS Xtra 1"],
 "4741946": ["beIN SPORTS 3"],
 "4741951": ["beIN SPORTS 4"],
 "4750742": ["beIN SPORTS 9"],
 "4876356": ["Thmanyah 3 HD", "Thmanyah App", "KTV Sports"],
 "4886674": ["beIN SPORTS 2"],
 "4886675": ["beIN SPORTS 5"],
 "4886719": ["beIN SPORTS 6"],
 "4886721": ["beIN SPORTS 7"],
 "4732585": ["STC App", "Starzplay"],
 "4741945": ["beIN 4K", "beIN SPORTS 1", "beIN SPORTS Xtra 1", "beIN SPORTS 1 EN"],
 "4750745": ["beIN SPORTS 3"],
 "4755307": ["MBC Shahid Sports"],
 "4886671": ["beIN SPORTS 5"],
 "4886672": ["beIN SPORTS 2"],
 "4886718": ["beIN SPORTS 4"],
 "4732584": ["STC App", "Starzplay"],
 "4750747": ["beIN SPORTS 1", "beIN SPORTS Xtra 1", "beIN SPORTS 1 EN"],
 "4732589": ["STC App", "Starzplay"],
 "4750744": ["beIN SPORTS 5", "beIN SPORTS 2 EN"],
 "4732581": ["STC App", "Starzplay"],
 "4732582": ["STC App", "Starzplay"],
 "4741942": ["beIN SPORTS 3"],
 "4741943": ["beIN SPORTS 4"],
 "4741948": ["beIN SPORTS 1", "beIN SPORTS 1 EN", "beIN SPORTS Xtra 1"],
 "4755305": ["MBC Shahid Sports"],
 "4750749": ["beIN SPORTS 5", "beIN SPORTS 2 EN"],
 "4876357": ["Thmanyah 3 HD", "Thmanyah App", "KTV Sports"],
 "4886673": ["beIN SPORTS Xtra 5"],
 "4886677": ["beIN SPORTS Xtra 6"],
 "4886716": ["beIN SPORTS Xtra 3"],
 "4886720": ["beIN SPORTS 2"],
 "4741950": ["beIN 4K", "beIN SPORTS Xtra 1", "beIN SPORTS 1 EN", "beIN SPORTS 1"],
 "4755302": ["MBC Shahid Sports"],
 "4732587": ["STC App", "Starzplay"],
 "4750746": ["beIN SPORTS 4"],
 "4750752": ["beIN SPORTS 5"],
 "4755301": ["MBC Shahid Sports"],
 "4886715": ["beIN SPORTS 2"],
 "4732590": ["STC App", "Starzplay"],
 "4750748": ["beIN SPORTS Xtra 1", "beIN SPORTS 1 EN", "beIN SPORTS 1"],
 "4876161": ["Thmanyah Channels", "Thmanyah App"],
 "4876160": ["Thmanyah Channels", "Thmanyah App"],
 "4741947": ["beIN 4K", "beIN SPORTS 1 EN", "beIN SPORTS Xtra 1", "beIN SPORTS 1"],
 "4750750": ["beIN SPORTS 2 EN", "beIN SPORTS 2"]
}''')
lf_map={int(k): {'channels': v} for k,v in LF_BY_GAME.items()}

def map_lf_channel(raw):
    s=raw.strip()
    m=re.fullmatch(r'beIN SPORTS (\d+)',s)
    if m:
        n=int(m.group(1)); cid=f'beinsports{n}'
        c=reg_by_id.get(cid)
        return cid, (c.get('name_ar') if c and c.get('name_ar') else f'بي إن سبورت {n}'), (c.get('name_en') if c else s), None, (c.get('kind') if c and c.get('kind') else 'tv')
    m=re.fullmatch(r'beIN SPORTS Xtra (\d+)',s)
    if m:
        n=int(m.group(1)); cid=f'beinsportsxtra{n}'
        c=reg_by_id.get(cid)
        return cid, (c.get('name_ar') if c and c.get('name_ar') else f'بي إن سبورت إكسترا {n}'), (c.get('name_en') if c else s), None, (c.get('kind') if c and c.get('kind') else 'tv')
    table={
      'beIN 4K': ('bein4k','بي إن 4K','beIN 4K',None,'tv'),
      'beIN SPORTS 1 EN': ('beinsportsen1','بي إن سبورت 1 إنجليزية','beIN SPORTS 1 EN',None,'tv'),
      'beIN SPORTS 2 EN': ('beinsports2en','بي إن سبورت 2 إنجليزية','beIN Sports 2 English',None,'tv'),
      'beIN SPORTS HD 1 (Turkey)': ('beinsports1turkey','بي إن سبورت 1 تركيا','beIN Sports HD 1 (Turkey)',None,'tv'),
      'beIN SPORTS HD 2 (Turkey)': ('beinsports2turkey','بي إن سبورت 2 تركيا','beIN Sports HD 2 (Turkey)',None,'tv'),
      'MBC Shahid Sports': ('shahid','إم بي سي شاهد رياضة','MBC Shahid Sports',None,'app'),
      'MBC Action': ('mbcaction','إم بي سي أكشن','MBC Action',None,'tv'),
      'STC App': ('stc-tv','إس تي سي تي في','STC App',None,'app'),
      'Starzplay': ('starzplay-admn','ستارزبلاي','Starzplay',None,'app'),
      'Thmanyah App': ('thmanyahapp','تطبيق ثمانية','Thmanyah App','ثمانية','app'),
      'Thmanyah Channels': ('thmanyahchannels','قنوات ثمانية','Thmanyah Channels','ثمانية','platform'),
      'Thmanyah 1 HD': ('thmanyah1','ثمانية 1','Thmanyah 1 HD',None,'tv'),
      'Thmanyah 2 HD': ('thmanyah2','ثمانية 2','Thmanyah 2 HD',None,'tv'),
      'Thmanyah 3 HD': ('thmanyah3','ثمانية 3','Thmanyah 3 HD',None,'tv'),
      'KTV Sports': ('ktvsports','الكويت الرياضية','KTV Sports',None,'tv'),
      'Arryadia HD3': ('arryadia','المغربية الرياضية','Arryadia HD3',None,'tv'),
      'Iraqi Sports': ('iraqiasport','العراقية الرياضية','Iraqi Sports',None,'tv'),
      'Iraqia Syriac': ('iraqiasyriac','العراقية السريانية','Iraqia Syriac',None,'tv'),
      'Time Sports': ('time-sport','تايم سبورت','Time Sports',None,'terrestrial'),
      'ON Sport': ('onsport','أون سبورت','ON Sport',None,'tv'),
      'On Sport Max': ('onsportmax','أون سبورت ماكس','On Sport Max',None,'tv'),
      'Dubai Sports 1': ('dubaisports1','دبي الرياضية 1','Dubai Sports 1',None,'tv'),
      'Dubai Sports 2': ('dubaisports2','دبي الرياضية 2','Dubai Sports 2',None,'tv'),
      'AD Sports 1': ('abudhabisports','أبو ظبي الرياضية 1','AD Sports 1',None,'tv'),
      'الكأس 1': ('alkassone','الكأس 1','Alkass 1',None,'tv'),
      'الكأس 2': ('alkasstwo','الكأس 2','Alkass 2',None,'tv'),
      'الكأس 4': ('alkassfour','الكأس 4','Alkass 4',None,'tv'),
      'Alkass Sports': ('alkasssports','الكأس','Alkass Sports',None,'tv'),
      'OneFootball PPV': ('onefootballppv','ون فوتبول PPV','OneFootball PPV','OneFootball','app'),
      'Apple TV': ('appletv','أبل تي في','Apple TV',None,'app'),
      'Sharjah Sports': ('sharjahsport','الشارقة الرياضية','Sharjah Sports',None,'tv'),
      "Barclays Women's Super League YouTube": ('barclayswsl_youtube',"الدوري الإنجليزي للسيدات يوتيوب","Barclays Women's Super League YouTube",'YouTube','web'),
      "Barclays Women's Super League 2 YouTube": ('barclayswsl2_youtube',"دوري الدرجة الثانية للسيدات الإنجليزي يوتيوب","Barclays Women's Super League 2 YouTube",'YouTube','web'),
      'Fanatiz (Watch it live)': ('fanatiz','فاناتيز','Fanatiz','Fanatiz','app'),
      'LPF Play (plan plus)': ('lpfplay','LPF Play','LPF Play','LPF','app'),
      'Maraya App': ('marayaapp','مرايا','Maraya App','Maraya','app'),
      'Sharjah Sports 3': ('sharjahsport3','الشارقة الرياضية 3','Sharjah Sports 3',None,'tv'),
    }
    if s in table: return table[s]
    return None

def sats_of(cid, with_verified=True):
    c=reg_by_id.get(cid)
    if not c: return []
    out=[]
    for st in c.get('satellites') or []:
        d=dict(st)
        if with_verified:
            d['verified']=bool(st.get('verified', False))
        else:
            d.pop('verified', None)
        out.append(d)
    return out

def make_channel_obj(raw, lf_entry=None, commentator=None):
    meta=map_lf_channel(raw)
    if not meta:
        raise ValueError('unmapped channel '+raw)
    cid,name_ar,name_en,platform,kind=meta
    return {
      'name': raw,
      'name_ar': name_ar,
      'name_en': name_en,
      'channel_id': cid,
      'platform': platform,
      'commentator': commentator,
      'kind': kind,
      'satellites': sats_of(cid, True),
      'sources': ['livefootballtv.info'],
    }

PRIORITY={'beinsports1':0,'beinsports2':1,'beinsports3':2,'beinsports4':3,'beinsports5':4,'beinsports6':5,'beinsports7':6,'beinsports8':7,'beinsports9':8}
def sort_key(ch_obj, idx):
    cid=ch_obj['channel_id']
    if cid in PRIORITY: return (0,PRIORITY[cid],idx)
    if cid.startswith('beinsportsxtra'): return (1,int(cid.replace('beinsportsxtra','') or 99),idx)
    if cid.startswith('beinsports') and cid.endswith('en'): return (2,0 if cid=='beinsportsen1' else 1,idx)
    if cid=='bein4k': return (3,0,idx)
    return (4,idx,idx)

tgt=[m for m in up_obj['matches'] if '2026-12-18'<=m['kickoff'][:10]<='2026-12-24']
UPD_TS='2026-12-17T21:15:00Z'

def apply_to(arr, is_upcoming, label):
    by_id={m['game_id']:m for m in arr}
    stats_changed=0; conflicts=[]; added_channels=0; filled_empty=0
    for m in tgt:
        gid=m['game_id']
        mm=by_id.get(gid)
        if not mm: continue
        e=lf_map.get(gid)
        if not e: continue
        lf_chs=[make_channel_obj(raw) for raw in e['channels']]
        lf_ids=[c['channel_id'] for c in lf_chs]
        existing_chs=mm.get('channels') or []
        existing_ids=[c.get('channel_id') for c in existing_chs]
        existing_channel=mm.get('channel')
        if not existing_chs and not existing_channel:
            order=sorted(range(len(lf_chs)), key=lambda i: sort_key(lf_chs[i], i))
            new_chs=[lf_chs[i] for i in order]
            primary=new_chs[0]
            mm['channel']=primary['name_ar']
            mm['channel_ar']=primary['name_ar']
            mm['channels']=new_chs
            sats=[]; seen=set()
            for c in new_chs:
                for st in c['satellites']:
                    st2={k:v for k,v in st.items() if k!='verified'}
                    k=(st2.get('satellite'),st2.get('frequency'),st2.get('polarity'),st2.get('symbol_rate'),st2.get('transponder_id'))
                    if k not in seen: seen.add(k); sats.append(st2)
            mm['satellites']=sats
            filled_empty+=1; added_channels+=len(new_chs)
            mm['channels_updated_at']=UPD_TS
            stats_changed+=1
        else:
            overlap=set(existing_ids) & set(lf_ids)
            if not overlap:
                conflicts.append({'game_id':gid,'date':m['kickoff'][:10],'match':f"{m['home_ar']} x {m['away_ar']}",'existing_channel':existing_channel,'lftv_channels':[map_lf_channel(x)[0] for x in e['channels']]})
                continue
            add=[c for c in lf_chs if c['channel_id'] not in existing_ids]
            if not add:
                if mm.get('channel_ar') is None and mm.get('channel') and re.search('[\u0600-\u06FF]', mm.get('channel')):
                    mm['channel_ar']=mm['channel']; stats_changed+=1
                continue
            seen_ids=set(existing_ids); add_ded=[]
            for c in add:
                if c['channel_id'] in seen_ids: continue
                seen_ids.add(c['channel_id']); add_ded.append(c)
            mm['channels']=existing_chs+add_ded
            sats=list(mm.get('satellites') or [])
            seen=set((s.get('satellite'),s.get('frequency'),s.get('polarity'),s.get('symbol_rate'),s.get('transponder_id')) for s in sats)
            for c in add_ded:
                for st in c['satellites']:
                    st2={k:v for k,v in st.items() if k!='verified'}
                    k=(st2.get('satellite'),st2.get('frequency'),st2.get('polarity'),st2.get('symbol_rate'),st2.get('transponder_id'))
                    if k not in seen: seen.add(k); sats.append(st2)
            mm['satellites']=sats
            if mm.get('channel_ar') is None and mm.get('channel'):
                mm['channel_ar']=mm['channel']
            mm['channels_updated_at']=UPD_TS
            added_channels+=len(add_ded); stats_changed+=1
    return stats_changed, conflicts, added_channels, filled_empty

st_up=apply_to(up_obj['matches'], True, 'upcoming')
st_fx=apply_to(fx_obj['matches'], False, 'fixtures')
for obj in (up_obj, fx_obj):
    if 'livefootballtv' not in obj.get('source',''):
        obj['source']=obj.get('source','')+' + livefootballtv.info (channels)'
json.dump(up_obj, open(BASE+'fixtures_upcoming.json','w',encoding='utf-8'), ensure_ascii=False, indent=1)
json.dump(fx_obj, open(BASE+'fixtures.json','w',encoding='utf-8'), ensure_ascii=False, indent=1)
print('SUMMARY', json.dumps({'changed_up':st_up[0],'changed_fx':st_fx[0],'filled_empty':st_up[3],'added_ch':st_up[2],'conflicts_up':len(st_up[1]),'conflicts_fx':len(st_fx[1]),'conflicts':st_fx[1]}, ensure_ascii=False))
