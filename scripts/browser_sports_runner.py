#!/usr/bin/env python3
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from browser_sports_collect import *  # noqa

try:  # حارس last5 المشترك (scripts/last5_guard.py): ممنوع مستقبلي/من غير نتيجة/سالب/مكرر
    import last5_guard as _l5
except Exception:  # pragma: no cover
    _l5 = None


def last5_rows(games, now, limit=5):
    """آخر 5 مباريات خلصت فعلًا — من صفوف games الخام لـ365 عبر mrow، وممرّرة على last5_guard.

    نفس قاعدة last5_guard.clean_rows: statusGroup=4 (finished) بس، وكيك أوفه قبل دلوقتي
    (ممنوع ماتش مستقبلي)، ونتيجة موجودة غير سالبة (ممنوع null أو -1--1)، وبدون تكرار،
    الأحدث أولًا وآخر limit صفوف.
    """
    rows = [mrow(x) for x in games or [] if isinstance(x, dict)]
    if _l5 is not None:
        kept, _dropped = _l5.clean_rows(rows, now=now, limit=limit)
        return kept
    # احتياطي لو الحارس مش موجود: نفس القاعدة محليًا
    done = {"finished", "ft", "ended", "fulltime", "full-time", "full_time", "انتهت", "aet", "pen"}
    kept, seen = [], set()
    for r in rows:
        if str(r.get("status") or "").strip().lower() not in done:
            continue
        ko = piso(r.get("kickoff"))
        if ko is None:
            continue
        if ko.tzinfo is None:
            ko = ko.replace(tzinfo=now.tzinfo)
        if ko > now:
            continue
        hs, as_ = r.get("home_score"), r.get("away_score")
        if not isinstance(hs, int) or not isinstance(as_, int) or hs < 0 or as_ < 0:
            continue
        key = str(r.get("game_id")) if r.get("game_id") is not None else None
        if key is not None and key in seen:
            continue
        if key is not None:
            seen.add(key)
        kept.append(r)
    kept.sort(key=lambda r: piso(r.get("kickoff")) or now, reverse=True)
    return kept[:limit] if limit is not None else kept

def c365(S,targets,L,cache,now):
    site={"live":f"{API}/games/allscores/?{AP}&sports=1","game":f"{API}/game/?gameId={{gid}}&langId={{lid}}&timezoneName=Africa/Cairo&userCountryId=63","stats":f"{API}/game/stats/?games={{gid}}&{AP}","results":f"{API}/games/results/?competitors={{cid}}&{AP}","standings":f"{API}/standings/?competitions={{comp}}&{AP}"}
    st={"targets":len(targets),"fetched":0,"lineups":0,"complete":0,"fields":0,"goals":0,"cards":0,"subs":0,"statistics":0,"last5":0,"h2h":0,"standings":0,"injuries":0,"bench":0,"weather":0}
    hd={"Accept":"application/json, text/plain, */*","Referer":"https://www.365scores.com/","Origin":"https://www.365scores.com"}
    tc={}; tabc={}; geo=cache.setdefault("geocode",{})
    def team_res(cid):
        k=str(cid)
        if k in tc: return tc[k]
        p=S.req("365scores",site["results"].format(cid=cid),headers=hd,retries=1,timeout=15000); tc[k]=p.get("games") if isinstance(p,dict) and isinstance(p.get("games"),list) else []; pause(.35,.9); return tc[k]
    def table(comp):
        k=str(comp)
        if k in tabc: return tabc[k]
        p=S.req("365scores",site["standings"].format(comp=comp),headers=hd,retries=1,timeout=15000); ts=p.get("standings") if isinstance(p,dict) else None
        t=next((x for x in ts if isinstance(x,dict) and x.get("competitionId")==comp),ts[0]) if isinstance(ts,list) and ts else None
        tabc[k]=t if isinstance(t,dict) else None; pause(.35,.9); return tabc[k]
    def weather(venue,ko):
        if not venue or ko is None or abs((ko-now).total_seconds())>72*3600: return None
        g=geo.get(venue)
        if not isinstance(g,dict) or g.get("lat") is None:
            p=S.req("openmeteo",f"https://geocoding-api.open-meteo.com/v1/search?name={urllib.parse.quote(venue)}&count=1&language=ar&format=json",retries=0,timeout=12000)
            r=(p.get("results") or [None])[0] if isinstance(p,dict) else None
            g={"lat":r.get("latitude"),"lon":r.get("longitude"),"name":r.get("name"),"country":r.get("country")} if isinstance(r,dict) else {"lat":None,"lon":None}; geo[venue]=g; pause(.3,.8)
        if g.get("lat") is None or g.get("lon") is None: return None
        f=S.req("openmeteo",f"https://api.open-meteo.com/v1/forecast?latitude={g['lat']}&longitude={g['lon']}&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=Africa/Cairo",retries=0,timeout=12000)
        cur=f.get("current") if isinstance(f,dict) else None
        if not isinstance(cur,dict): return None
        S.st("openmeteo")["status"]="ok"
        return {"temperature_c":cur.get("temperature_2m"),"humidity":cur.get("relative_humidity_2m"),"wind_kmh":cur.get("wind_speed_10m"),"code":cur.get("weather_code"),"place":g.get("name"),"country":g.get("country"),"source":"open-meteo","fetched_at":iso_u()}
    for e in targets:
        gid=e.get("game_id")
        if gid is None: continue
        p=S.req("365scores",site["game"].format(gid=gid,lid=27),headers=hd,retries=1,timeout=15000)
        if not isinstance(p,dict) or not isinstance(p.get("game"),dict): pause(.5,1.1); continue
        g=p["game"]; st["fetched"]+=1
        mem={m["id"]:m for m in g.get("members") or [] if isinstance(m,dict) and m.get("id") is not None}; mn={k:(ct(v.get("name")) or "") for k,v in mem.items()}
        hc,ac=g.get("homeCompetitor") or {},g.get("awayCompetitor") or {}
        hr=hc.get("lineups") if isinstance(hc.get("lineups"),dict) else {}; ar=ac.get("lineups") if isinstance(ac.get("lineups"),dict) else {}
        real=any(isinstance(m,dict) and m.get("status") in (1,2) for raw in (hr,ar) for m in raw.get("members") or [])
        en={}
        if real:
            ep=S.req("365scores",site["game"].format(gid=gid,lid=1),headers=hd,retries=1,timeout=15000)
            if isinstance(ep,dict) and isinstance(ep.get("game"),dict):
                for m in ep["game"].get("members") or []:
                    if isinstance(m,dict) and m.get("id") is not None and ct(m.get("name")): en[m["id"]]=ct(m.get("name"))
            pause(.35,.9)
        hrow,arow=side365(hc,mem,en),side365(ac,mem,en); hn,an=len(hrow["starters"]),len(arow["starters"]); gs=str(gid); proof=f"https://www.365scores.com/ar/football/match/{gs}"
        if hn or an:
            if app_line(L,gs,hrow,arow,"browser-365scores",proof,None,now.isoformat()): st["lineups"]+=1
            if hn>=11 and an>=11: st["complete"]+=1
        vb=g.get("venue") if isinstance(g.get("venue"),dict) else {}; vn=ct(vb.get("name")); va=ct(vb.get("nameAr") or vb.get("name_ar") or vb.get("arabicName"))
        offs=[o for o in g.get("officials") or [] if isinstance(o,dict) and ct(o.get("name"))]
        f={"venue":vn,"venue_ar":va,"referee":ct(offs[0].get("name")) if offs else None,"referee_ar":ct(offs[0].get("nameAr") or offs[0].get("name_ar")) if offs else None,"attendance":vb.get("attendance")}
        if hn or an:
            f["lineup"]={"home":hn,"away":an,"home_formation":hrow.get("formation"),"away_formation":arow.get("formation"),"source":"browser-365scores"}
            if hn>=11 and an>=11: f["lineup"]["complete"]=True; e["lineups_available"]=True
        st["fields"]+=app_fields(e,f,"browser-365scores",proof)
        goals,cards,subs,raw,sides=events365(g,mn)
        if raw: setf(e,"events",raw,"browser-365scores",proof,True)
        if goals: setf(e,"goals",goals,"browser-365scores",proof,True); st["goals"]+=len(goals)
        if cards: setf(e,"cards",cards,"browser-365scores",proof,True); st["cards"]+=len(cards)
        if subs: setf(e,"substitutions",subs,"browser-365scores",proof,True); st["subs"]+=len(subs)
        sp=S.req("365scores",site["stats"].format(gid=gid),headers=hd,retries=1,timeout=15000); stats=stats365(sp,sides)
        if stats: setf(e,"statistics",stats,"browser-365scores",site["stats"].format(gid=gid),True); st["statistics"]+=1
        pause(.35,.9)
        if hn or an:
            bench={"home":[{"name":x.get("name"),"name_ar":x.get("name_ar"),"number":x.get("number"),"position":x.get("position")} for x in hrow.get("bench") or [] if x.get("name") or x.get("name_ar")],"away":[{"name":x.get("name"),"name_ar":x.get("name_ar"),"number":x.get("number"),"position":x.get("position")} for x in arow.get("bench") or [] if x.get("name") or x.get("name_ar")]}
            if bench["home"] or bench["away"]: setf(e,"bench",bench,"browser-365scores",proof,True); st["bench"]+=1
            inj={"home":[],"away":[]}
            for sk,raw_ in (("home",hr),("away",ar)):
                for m in raw_.get("members") or []:
                    if isinstance(m,dict) and m.get("status")==3:
                        info=mem.get(m.get("id")) or {}; nm=ct(info.get("name"))
                        if nm: inj[sk].append({"name":nm,"number":info.get("jerseyNumber"),"id":m.get("id")})
            if inj["home"] or inj["away"]: setf(e,"injuries",inj,"browser-365scores",proof,True); st["injuries"]+=1
        hid=(g.get("homeCompetitor") or {}).get("id"); aid=(g.get("awayCompetitor") or {}).get("id"); cid=g.get("competitionId")
        if isinstance(hid,int) and isinstance(aid,int):
            hgs,ags=team_res(hid),team_res(aid)
            for sk,gs_,fid in (("home",hgs,hid),("away",ags,aid)):
                rec=last5_rows(gs_,now,5)
                if rec: setf(e,f"last5_{sk}",rec,"browser-365scores",site["results"].format(cid=fid),True); st["last5"]+=1
            h2h=[]; seen=set()
            for x in hgs+ags:
                if not isinstance(x,dict): continue
                a,b=(x.get("homeCompetitor") or {}).get("id"),(x.get("awayCompetitor") or {}).get("id")
                if {a,b}=={hid,aid} and x.get("id") not in seen: seen.add(x.get("id")); h2h.append(mrow(x))
            if h2h:
                h2h.sort(key=lambda r:r.get("kickoff") or "",reverse=True); setf(e,"h2h",h2h,"browser-365scores",proof,True); st["h2h"]+=1
        if isinstance(cid,int):
            tb=table(cid)
            if tb:
                rows=tb.get("rows") or []
                for sk,fid in (("home",hid),("away",aid)):
                    for r in rows:
                        if (r.get("competitor") or {}).get("id")==fid:
                            card={"competition_id":cid,"competition_name":ct(tb.get("displayName")),"season":tb.get("seasonNum"),"team":ct((r.get("competitor") or {}).get("name")),"position":r.get("position"),"points":num(r.get("points")),"played":r.get("gamePlayed"),"wins":r.get("gamesWon"),"draws":r.get("gamesEven"),"losses":r.get("gamesLost"),"goals_for":r.get("for"),"goals_against":r.get("against"),"rows_in_table":len(rows)}
                            setf(e,f"standings_{sk}",{k:v for k,v in card.items() if v is not None},"browser-365scores",site["standings"].format(comp=cid)); st["standings"]+=1; break
        ko=piso(e.get("kickoff")); w=weather(e.get("venue") or vn,ko)
        if w: setf(e,"weather",w,"open-meteo","https://api.open-meteo.com/v1/forecast",True); st["weather"]+=1
        cache.setdefault("matches",{}).setdefault(gs,{}).setdefault("sources",{})["365scores"]={"checked_at":now.isoformat(),"lineups_home":hn,"lineups_away":an,"has_real_lineups":real,"proof":proof}
        pause(.5,1.2)
    S.st("365scores")["status"]="ok" if st["fetched"] else "empty"
    return st

def fm_headers(S,pq):
    c=S.__dict__.setdefault("_fm",{})
    if not c.get("loaded"):
        c["loaded"]=True; html=S.req("fotmob","https://www.fotmob.com/",retries=1,timeout=20000,raw=True)
        ch=re.search(r'src="([^"]*_next/static/chunks/pages/_app-[^"]+\.js)"',html or "")
        if not ch: c["ready"]=False; c["problem"]="no chunk"; return {}
        u=ch.group(1); u=("https://www.fotmob.com"+u) if u.startswith("/") else u
        js=S.req("fotmob",u,retries=1,timeout=25000,raw=True) or ""
        foo=re.search(r'foo:"(production:[^"]+)"',js) or re.search(r'foo:"([^"]{6,})"',js); bt=re.findall(r"`((?:[^`\\]|\\.){64,})`",js); cl=re.search(r'\["fotmob-client"\][^`]*`[^`$]*\$\{[^}]+\}([^`$]+)`',js)
        c["foo"]=foo.group(1) if foo else None; c["secret"]=max(bt,key=len) if bt else None; c["cs"]=cl.group(1) if cl else None; c["ready"]=bool(c.get("foo") and c.get("secret")); c["problem"]=None if c["ready"] else "missing signer"
    if not c.get("ready"): return {}
    body={"url":pq,"code":int(time.time()*1000),"foo":c["foo"]}; bj=json.dumps(body,separators=(",",":"),ensure_ascii=False); sig=hashlib.md5((bj+c["secret"]).encode()).hexdigest().upper()
    h={"x-mas":base64.b64encode(json.dumps({"body":body,"signature":sig},separators=(",",":")).encode()).decode(),"Accept":"application/json, text/plain, */*","Referer":"https://www.fotmob.com/"}
    if c.get("cs"): h["fotmob-client"]=hashlib.md5((dt.datetime.now(dt.timezone.utc).strftime("%Y%m%d")+c["cs"]).encode()).hexdigest().upper()
    return h
def fm_nodes(node,out):
    if isinstance(node,dict):
        h,a=node.get("home"),node.get("away")
        if isinstance(h,dict) and isinstance(a,dict) and h.get("name") and a.get("name") and isinstance(node.get("id"),(int,str)): out.append(node); return
        for v in node.values(): fm_nodes(v,out)
    elif isinstance(node,list):
        for v in node: fm_nodes(v,out)
def fm_name(side):
    if not isinstance(side,dict): return None
    for k in ("name","longName","shortName"):
        if isinstance(side.get(k),str) and side[k].strip(): return side[k].strip()
    return None
def cfotmob(S,targets,L,cache,now):
    st={"days":0,"matched":0,"details":0,"lineups":0,"complete":0,"fields":0}; tz=now.tzinfo; byd={}
    dates=sorted({((piso(e.get("kickoff")) or now).astimezone(tz)).date().isoformat() for e in targets})
    for day in dates[:3]:
        path="/api/data/matches"; q=f"date={day.replace('-','')}&timezone=Africa/Cairo&ccode3=EGY"; h=fm_headers(S,path+"?"+q)
        p=S.req("fotmob","https://www.fotmob.com"+path+"?"+q,headers=h or None,retries=1,timeout=20000); rows=[]
        if p: fm_nodes(p,rows)
        if rows: st["days"]+=1
        byd[day]=rows; pause(.7,1.5)
    matched=[]
    for e in targets:
        ko=piso(e.get("kickoff"))
        if not ko: continue
        day=ko.astimezone(tz).date().isoformat(); hits=[]
        for nd in byd.get(day,[]):
            hn,an=fm_name(nd.get("home")),fm_name(nd.get("away"))
            if (side_ok(names(e,"home"),[hn]) and side_ok(names(e,"away"),[an])) or (side_ok(names(e,"home"),[an]) and side_ok(names(e,"away"),[hn])): hits.append(nd)
        if len(hits)==1 and hits[0].get("id") is not None: matched.append((e,str(hits[0]["id"])))
    st["matched"]=len(matched); extract=None
    try:
        import collect_fotmob as cf; extract=cf.extract_details
    except Exception as ex: S.st("fotmob")["errors"].append(f"import:{ex}")
    for e,fid in matched:
        path="/api/data/matchDetails"; q=f"matchId={fid}"; h=fm_headers(S,path+"?"+q); p=S.req("fotmob","https://www.fotmob.com"+path+"?"+q,headers=h or None,retries=1,timeout=20000)
        if not isinstance(p,dict): pause(.5,1.2); continue
        st["details"]+=1; d=None
        if extract:
            try: d=extract(p,lambda _x:None)
            except Exception: d=None
        content=p.get("content") if isinstance(p.get("content"),dict) else {}
        if not d:
            lb=content.get("lineups") if isinstance(content.get("lineups"),dict) else {}
            d={"lineups":{"home":[],"away":[],"formation_home":ct((lb.get("homeTeam") or {}).get("formation")),"formation_away":ct((lb.get("awayTeam") or {}).get("formation"))},"referee":ct((content.get("referee") or {}).get("name") if isinstance(content.get("referee"),dict) else content.get("referee")),"venue":ct((content.get("venue") or {}).get("name") if isinstance(content.get("venue"),dict) else None)}
        lb=d.get("lineups") if isinstance(d.get("lineups"),dict) else {}
        def shape(ps):
            out=[]
            for x in ps[:20]:
                if not isinstance(x,dict) or not ct(x.get("name")): continue
                out.append({"id":x.get("player_id") or x.get("id"),"athlete_id":x.get("player_id"),"name":ct(x.get("name")),"name_ar":ct(x.get("name_ar")),"number":x.get("number"),"position":x.get("position"),"position_ar":None,"role":None,"line":None,"field_position":x.get("grid") if isinstance(x.get("grid"),int) else None,"rating":None,"image":x.get("image")})
            return out
        hs,as_=shape(lb.get("home") or []),shape(lb.get("away") or []); gs=str(e.get("game_id")); proof=f"https://www.fotmob.com/ar/matches/{fid}"
        f={"referee":d.get("referee"),"venue":d.get("venue"),"venue_ar":d.get("venue_ar"),"attendance":d.get("attendance"),"fotmob_id":fid}
        if hs or as_:
            rh={"team":ct(e.get("home")),"formation":lb.get("formation_home"),"status":None,"starters":hs,"bench":shape(lb.get("subs_home") or [])}
            ra={"team":ct(e.get("away")),"formation":lb.get("formation_away"),"status":None,"starters":as_,"bench":shape(lb.get("subs_away") or [])}
            if app_line(L,gs,rh,ra,"browser-fotmob",proof,None,now.isoformat()): st["lineups"]+=1
            f["lineup"]={"home":len(hs),"away":len(as_),"home_formation":lb.get("formation_home"),"away_formation":lb.get("formation_away"),"source":"browser-fotmob"}
            if len(hs)>=11 and len(as_)>=11: st["complete"]+=1; e["lineups_available"]=True
            bn={"home":[x["name"] for x in rh["bench"] if x.get("name")],"away":[x["name"] for x in ra["bench"] if x.get("name")]}
            if bn["home"] or bn["away"]: setf(e,"bench",bn,"browser-fotmob",proof)
        st["fields"]+=app_fields(e,f,"browser-fotmob",proof)
        cache.setdefault("matches",{}).setdefault(gs,{}).setdefault("sources",{})["fotmob"]={"checked_at":now.isoformat(),"match_id":fid,"lineups_home":len(hs),"lineups_away":len(as_),"proof":proof}
        pause(.6,1.4)
    S.st("fotmob")["status"]="ok" if (st["details"] or st["days"]) else "empty"; return st

LABELS={"referee":["الحكم","حكم المباراة","Referee"],"venue":["الملعب","الاستاد","الأستاد","Stadium","Venue"],"commentator":["المعلق","Commentator"]}
def labeled(t):
    out={}
    for k,ls in LABELS.items():
        for lb in ls:
            m=re.search(re.escape(lb)+r"\s*[:：\-–]?\s*\n?\s*([^\n|•]{2,70})",t,re.I)
            if m:
                v=ct(m.group(1),70)
                if v and not re.search(r"^(الحكم|الملعب|المعلق|Referee|Stadium|Venue|Commentator)$",v,re.I): out[k]=v; break
    return out
def chtml(S,sites,targets,cache,now,maxs,deadline):
    st={"sites_tried":0,"pages":0,"matched":0,"fields":0,"skipped":0}; hs=[s for s in sites if s.get("kind","html")=="html" and s["id"] not in ("ysscores","livefeed")]
    for i,site in enumerate(hs):
        if i>=maxs or time.time()>deadline: st["skipped"]+=len(hs)-i; break
        st["sites_tried"]+=1; pg=S.goto(site["id"],site["url"],retries=0,timeout=35000)
        if not pg: continue
        st["pages"]+=1
        try:
            txt=pg.inner_text("body") or ""; ancs=pg.evaluate("()=>[...document.querySelectorAll('a[href]')].map(a=>({h:a.href,t:(a.innerText||a.title||'').trim()})).slice(0,400)") or []
        except Exception: txt,ancs="",[]
        hits=[]
        for e in targets:
            for side in ("home","away"):
                for a in ancs:
                    if str(a.get("h","")).startswith("http") and any(n and len(n)>3 and norm(n) in norm(a.get("t")) for n in names(e,side)):
                        if e not in [h[0] for h in hits]: hits.append((e,a["h"]))
        if not hits:
            for e in targets:
                if any(n and norm(n) and norm(n) in norm(txt) for n in names(e,"home")+names(e,"away")):
                    f=labeled(txt)
                    if f: st["fields"]+=app_fields(e,f,f"browser-{site['id']}",site["url"]); st["matched"]+=1
            S.st(site["id"])["status"]="ok"; pause(1,2.2); continue
        for e,href in hits[:2]:
            if time.time()>deadline: break
            sub=S.goto(site["id"],href,retries=0,timeout=35000)
            if not sub: continue
            st["pages"]+=1
            try: ptxt=sub.inner_text("body") or ""
            except Exception: ptxt=""
            f=labeled(ptxt)
            if f: st["matched"]+=1; st["fields"]+=app_fields(e,f,f"browser-{site['id']}",href)
            cache.setdefault("matches",{}).setdefault(str(e.get("game_id")),{}).setdefault("sources",{})[f"browser-{site['id']}"]={"checked_at":now.isoformat(),"url":href,"fields":list(f.keys())}
            pause(1.2,2.6)
        S.st(site["id"])["status"]="ok"; pause(1,2.4)
    return st
def cyss(S,targets,cache,now):
    st={"pages":0,"matched":0,"fields":0}; pg=S.goto("ysscores","https://www.ysscores.com/ar/",retries=0,timeout=40000)
    if not pg: return st
    st["pages"]+=1
    try: txt=pg.inner_text("body") or ""; ancs=pg.evaluate("()=>[...document.querySelectorAll('a[href]')].map(a=>({h:a.href,t:(a.innerText||a.title||'').trim()})).slice(0,500)") or []
    except Exception: txt,ancs="",[]
    hits=[]
    for e in targets:
        for side in ("home","away"):
            for n in names(e,side):
                if len(n)<3: continue
                for a in ancs:
                    if norm(n) in norm(a.get("t")) and e not in [h[0] for h in hits]: hits.append((e,a.get("h"))); break
    for e,href in hits[:4]:
        sub=S.goto("ysscores",href,retries=0,timeout=40000)
        if not sub: continue
        st["pages"]+=1
        try: ptxt=sub.inner_text("body") or ""
        except Exception: ptxt=""
        f=labeled(ptxt)
        if f: st["matched"]+=1; st["fields"]+=app_fields(e,f,"browser-ysscores",href)
        cache.setdefault("matches",{}).setdefault(str(e.get("game_id")),{}).setdefault("sources",{})["ysscores"]={"checked_at":now.isoformat(),"url":href,"fields":list(f.keys())}
        pause(1.4,2.8)
    if not hits:
        for e in targets:
            if any(n and norm(n) in norm(txt) for n in names(e,"home")+names(e,"away")):
                f=labeled(txt)
                if f: st["fields"]+=app_fields(e,f,"browser-ysscores","https://www.ysscores.com/ar/"); st["matched"]+=1
    S.st("ysscores")["status"]="ok"; return st

def run_details(args):
    now=now_c(); tz=now.tzinfo; rep={"updated_at":now.isoformat(),"mode":"details","sites":{}}; S=Sess(rep,args.headed); t0=time.time(); dl=t0+args.time_budget_minutes*60
    fx=lj(FIX,None)
    if not isinstance(fx,dict) or not isinstance(fx.get("matches"),list): print("fixtures.json missing"); return 1
    entries=fx["matches"]; L=lj(LIN,{})
    if not isinstance(L,dict): L={}
    L.setdefault("games",{}); L.setdefault("players",{}); cache=lj(CACHE,{})
    if not isinstance(cache,dict): cache={}
    cache.setdefault("matches",{})
    ranked=[]; near=0
    for e in entries:
        ko=piso(e.get("kickoff"))
        if not ko: continue
        delta=(ko.astimezone(tz)-now).total_seconds()/60; status=str(e.get("status") or "").lower(); gid=str(e.get("game_id") or "")
        checked=piso((cache["matches"].get(gid) or {}).get("checked_at")); age=(now-checked.astimezone(tz)).total_seconds()/60 if checked else 1e9
        nr=(-150<=delta<=90) or status in ("live","halftime"); up=0<delta<=48*60; due=False
        if nr: due=True
        elif up and (checked is None or age>240 or (not lcom(e) and age>30) or (delta<=180 and age>20)): due=True
        if not due: continue
        if nr: near+=1
        ranked.append((0 if nr else 1, abs(delta) if nr else min(age,1e8), abs(delta), e))
    ranked.sort(key=lambda x:(x[0],x[1],x[2])); targets=[x[3] for x in ranked[:args.max_matches]]
    rep["targets"]=[{"game_id":e.get("game_id"),"match":f"{e.get('home')} x {e.get('away')}","kickoff":e.get("kickoff"),"favorite":fav_entry(e)} for e in targets]
    rep["targets_total"]=len(targets); rep["near_kickoff"]=near; rep["favorites_targets"]=sum(1 for e in targets if fav_entry(e))
    print(f"details: {len(targets)} targets (near {near}) of {len(entries)}",flush=True)
    try:
        S.start(); sites=load_sites(S,rep)
        s365=c365(S,targets,L,cache,now); print("365scores:",json.dumps(s365,ensure_ascii=False),flush=True)
        sfm=cfotmob(S,targets,L,cache,now); print("fotmob:",json.dumps(sfm,ensure_ascii=False),flush=True)
        sys_=cyss(S,targets,cache,now); print("ysscores:",json.dumps(sys_,ensure_ascii=False),flush=True)
        shtml=chtml(S,sites,targets,cache,now,args.max_html_sites,dl); print("html:",json.dumps(shtml,ensure_ascii=False),flush=True)
        rep["collectors"]={"365scores":s365,"fotmob":sfm,"ysscores":sys_,"html_sites":shtml}
    except Exception as e:
        rep["fatal"]=f"{type(e).__name__}: {str(e)[:300]}"; rep["trace"]=traceback.format_exc()[-1200:]; print("ERROR details:",rep["fatal"],flush=True)
    finally: S.close()
    for e in targets:
        gid=str(e.get("game_id") or "")
        if gid: c=cache["matches"].setdefault(gid,{}); c["checked_at"]=now.isoformat(); c["last_run"]=iso_u()
    for gid in list(cache["matches"]):
        c=cache["matches"][gid]; ch=piso(c.get("checked_at")) if isinstance(c,dict) else None
        if ch and (now-ch.astimezone(tz))>dt.timedelta(days=4): cache["matches"].pop(gid,None)
    # حارس last5 قبل الكتابة: أي صف مستقبلي أو من غير نتيجة/سالب أو مكرر يتشال (حتى لو قديم من نسخة سابقة)
    if _l5 is not None:
        try:
            for e in entries:
                if isinstance(e,dict): _l5.clean_last5(e,now)
        except Exception as ex: rep["last5_guard_error"]=f"{type(ex).__name__}: {str(ex)[:200]}"
    cnt=lambda k:sum(1 for e in entries if e.get(k))
    rep["after"]={"fixtures_total":len(entries),"lineups_available":cnt("lineups_available"),"referee":cnt("referee"),"venue":cnt("venue"),"commentator":cnt("commentator"),"goals":cnt("goals"),"cards":cnt("cards"),"substitutions":cnt("substitutions"),"statistics":cnt("statistics"),"last5":cnt("last5_home")+cnt("last5_away"),"h2h":cnt("h2h"),"standings":cnt("standings_home")+cnt("standings_away"),"injuries":cnt("injuries"),"bench":cnt("bench"),"weather":cnt("weather"),"lineups_json_games":len(L.get("games") or {}),"lineups_json_complete":sum(1 for r in (L.get("games") or {}).values() if isinstance(r,dict) and len(((r.get("home") or {}).get("starters") or []))>=11 and len(((r.get("away") or {}).get("starters") or []))>=11)}
    rep["lineups_written_this_run"]=sum((rep.get("collectors",{}).get(k,{}) or {}).get("lineups",0) for k in ("365scores","fotmob","ysscores","html_sites"))
    rep["finished_at"]=iso_u(); rep["elapsed_s"]=round(time.time()-t0,1)
    fx["browser_details_updated_at"]=iso_u()
    wj(FIX,fx); wj(LIN,L,True); wj(CACHE,cache); wj(DREP,rep)
    print("DETAILS SUMMARY "+json.dumps({"targets":len(targets),"lineups_written":rep["lineups_written_this_run"],"complete_total":rep["after"]["lineups_json_complete"],"statistics":rep["after"]["statistics"],"last5":rep["after"]["last5"],"h2h":rep["after"]["h2h"],"standings":rep["after"]["standings"],"injuries":rep["after"]["injuries"],"weather":rep["after"]["weather"]},ensure_ascii=False),flush=True)
    return 0
