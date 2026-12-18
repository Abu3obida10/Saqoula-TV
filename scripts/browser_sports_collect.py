#!/usr/bin/env python3
"""browser_sports_collect.py — وكيل المتصفح الدائم لـ Espi TV (Saqoula-TV).
details: يجيب لكل فريقين التشكيل/الخطة/المقاعد/الحكم/الملعب/المعلق/الأهداف/الكروت/التبديلات/الإحصائيات/آخر 5/وجه لوجه/الترتيب/الإصابات/الطقس من كل المواقع.
ticks: النتائج اللحظية — المفضلة (ريال مدريد/الأهلي/مانشستر يونايتد) كل 2–3 ثواني والباقي كل 10 ثواني → live_ticks.json.
جلسة واحدة لكل موقع + مهلات عشوائية + timeout + retries + تقرير أخطاء. ممنوع اختراع؛ مصدر لكل حقل في field_sources. scripts/ + docs/data/ بس."""
import argparse, base64, datetime as dt, hashlib, json, os, pathlib, random, re, subprocess, sys, time, traceback, urllib.parse

ROOT = pathlib.Path(__file__).resolve().parent.parent
D = ROOT / "docs" / "data"
FIX, LIN, TICKS, SITESF, CACHE = D/"fixtures.json", D/"lineups.json", D/"live_ticks.json", D/"browser_sports_sites.json", D/"browser_sports_cache.json"
DREP, TREP, SRC = D/"browser_sports_details_report.json", D/"browser_sports_ticks_report.json", D/"sources.json"
UA = "Mozilla/5.0 (Linux; Android 11; SM-A515F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
API = "https://webws.365scores.com/web"
AP = "appTypeId=5&langId=27&timezoneName=Africa/Cairo&userCountryId=63"
FAV = re.compile(r"(ريال\s*مدريد|real\s*madrid|مانشستر\s*يونايتد|مانشستر\s*المتحده|manchester\s*united|man\s*united|man\s*utd)", re.I)
AHLY_AR, NOT_AHLY = re.compile(r"(النادي\s*الأهلي|الأهلي|الاهلي)"), re.compile(r"(جده|جدة|jeddah|tripoli|طرابلس|manama|المنامه|المنامة|dubai|دبي|doha|الدوحه|الدوحة)", re.I)
AHLY_EN = re.compile(r"\b(al[\s-]?ahly|ahly)\b", re.I)
SITES = [
 ("365scores","365scores","https://www.365scores.com/ar/football","api",f"{API}/games/allscores/?{AP}&sports=1",f"{API}/game/?gameId={{gid}}&langId={{lid}}&timezoneName=Africa/Cairo&userCountryId=63",f"{API}/game/stats/?games={{gid}}&{AP}",f"{API}/games/results/?competitors={{cid}}&{AP}",f"{API}/standings/?competitions={{comp}}&{AP}"),
 ("fotmob","FotMob","https://www.fotmob.com/ar","api",None,None,None,None,None),
 ("ysscores","Yalla Shoot","https://www.ysscores.com/ar/","html",None,None,None,None,None),
 ("livefeed","live-feed.net","https://live-feed.net/","html",None,None,None,None,None),
 ("flashscore","Flashscore","https://www.flashscore.com/","html",None,None,None,None,None),
 ("sofascore","Sofascore","https://www.sofascore.com/","html",None,None,None,None,None),
 ("kooora","Kooora","https://www.kooora.com/","html",None,None,None,None,None),
 ("yallakora","Yallakora","https://www.yallakora.com/","html",None,None,None,None,None),
 ("filgoal","FilGoal","https://www.filgoal.com/","html",None,None,None,None,None),
 ("btolat","Botola","https://www.btolat.com/","html",None,None,None,None,None),
 ("elbotola","Elbotola","https://www.elbotola.com/","html",None,None,None,None,None),
 ("goal","Goal","https://www.goal.com/ar","html",None,None,None,None,None),
 ("soccerway","Soccerway","https://int.soccerway.com/","html",None,None,None,None,None),
 ("besoccer","BeSoccer","https://www.besoccer.com/","html",None,None,None,None,None),
 ("worldfootball","WorldFootball","https://www.worldfootball.net/","html",None,None,None,None,None),
 ("livescore","LiveScore","https://www.livescore.com/","html",None,None,None,None,None),
 ("espn","ESPN","https://www.espn.com/soccer/scoreboard","html",None,None,None,None,None),
 ("bbc","BBC Sport","https://www.bbc.com/sport/football/scores-fixtures","html",None,None,None,None,None),
 ("skysports","Sky Sports","https://www.skysports.com/football/scores-fixtures","html",None,None,None,None,None),
 ("whoscored","WhoScored","https://www.whoscored.com/","html",None,None,None,None,None),
 ("transfermarkt","Transfermarkt","https://www.transfermarkt.com/","html",None,None,None,None,None),
 ("liveonsat","LiveOnSat","https://liveonsat.com/","html",None,None,None,None,None),
 ("7arif","7arif","https://www.7arif.com/","html",None,None,None,None,None),
]
BLOCK = {"facebook.com","twitter.com","x.com","instagram.com","youtube.com","youtu.be","tiktok.com","t.me","whatsapp.com","wa.me","google.com","duckduckgo.com","bing.com","wikipedia.org","github.com","reddit.com"}
STOP = {"fc","sc","cf","ac","afc","club","the","team","de","cd","ca","ud","rcd","sv","tsg","vfb","as","us","ss","cs","al","el","نادي","فريق","ال","و","xj"}
STATF = {"possession":"possession","total shots":"shots","shots on target":"shots_on_target","corners":"corners","offsides":"offsides","fouls":"fouls","yellow cards":"yellow_cards","red cards":"red_cards","passes completed":"passes_completed","pass accuracy":"pass_accuracy","expected goals":"expected_goals","big chances created":"big_chances_created","saves":"saves"}
EVT = {"goal":"goal","yellow card":"yellow_card","red card":"red_card","second yellow card":"second_yellow","substitution":"substitution","penalty":"penalty","own goal":"own_goal"}

def now_c():
    try:
        from zoneinfo import ZoneInfo; return dt.datetime.now(ZoneInfo("Africa/Cairo"))
    except Exception: return dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))
def now_u(): return dt.datetime.now(dt.timezone.utc)
def iso_u(x=None): return (x or now_u()).astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
def piso(v):
    if not isinstance(v,str) or not v: return None
    try:
        p=dt.datetime.fromisoformat(v.replace("Z","+00:00")); return p if p.tzinfo else p.replace(tzinfo=now_c().tzinfo)
    except ValueError: return None
def norm(v):
    if not isinstance(v,str): return ""
    t=re.sub("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]","",v).lower()
    t=re.sub("[إأآا]","ا",t).replace("ى","ي").replace("ة","ه").replace("ؤ","و").replace("ئ","ي")
    return re.sub(r"\s+"," ",re.sub(r"[^\w\u0600-\u06ff]+"," ",t)).strip()
def toks(v): return {w for w in norm(v).split() if w and w not in STOP and len(w)>1}
def side_ok(left,right):
    for l in left:
        if not isinstance(l,str) or len(l)<3: continue
        for r in right:
            if not isinstance(r,str) or len(r)<3: continue
            a,b=norm(l),norm(r)
            if not a or not b: continue
            if a==b: return True
            ta,tb=toks(l),toks(r)
            if ta and tb:
                it=ta&tb
                if it and (len(it)/min(len(ta),len(tb))>=0.6 or any(len(w)>=5 for w in it)): return True
            if len(a)>=4 and len(b)>=4 and (a in b or b in a): return True
    return False
def names(e,s): return [x for x in (e.get(s+"_ar"),e.get(s)) if isinstance(x,str) and x.strip()]
def fav_entry(e):
    s=" ".join(names(e,"home")+names(e,"away"))
    if FAV.search(s): return True
    if AHLY_EN.search(s) and not NOT_AHLY.search(s): return True
    for m in AHLY_AR.finditer(s):
        if not NOT_AHLY.search(s[m.end():m.end()+14]): return True
    return False
def lj(p,d):
    try: return json.loads(pathlib.Path(p).read_text(encoding="utf-8"))
    except Exception: return d
def wj(p,obj,compact=False):
    p=pathlib.Path(p); p.parent.mkdir(parents=True,exist_ok=True)
    t=json.dumps(obj,ensure_ascii=False,separators=(",",":")) if compact else json.dumps(obj,ensure_ascii=False,indent=1)
    tmp=p.with_suffix(p.suffix+".tmp"); tmp.write_text(t+"\n",encoding="utf-8"); tmp.replace(p)
    print(f"wrote {p.name} ({len(t)} bytes)",flush=True)
def ct(v,lim=120):
    if not isinstance(v,str): return None
    t=re.sub(r"\s+"," ",re.sub("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]","",v)).strip(" -–—:|•\t\r\n")
    return None if (not t or t.lower() in ("null","none","n/a","unknown","غير معروف","لم يعلن","-","--")) else t[:lim]
def pause(a=.8,b=2.2): time.sleep(random.uniform(a,b))
def num(v):
    if isinstance(v,bool) or v is None: return None
    if isinstance(v,(int,float)): return int(v) if float(v).is_integer() else round(float(v),2)
    if not isinstance(v,str): return None
    m=re.search(r"-?\d+(?:\.\d+)?",v.replace(",",""))
    if not m: return None
    f=float(m.group(0)); return int(f) if f.is_integer() else round(f,2)
def setf(e,k,v,src,proof=None,over=False):
    if v in (None,"",[],{}): return False
    if not over and e.get(k) not in (None,"",[],{}): return False
    e[k]=v; fs=e.get("field_sources"); fs=fs if isinstance(fs,dict) else {}; fs[k]=src; e["field_sources"]=fs
    if proof:
        fp=e.get("field_proofs"); fp=fp if isinstance(fp,dict) else {}; fp[k]=proof; e["field_proofs"]=fp
    return True

class Sess:
    def __init__(self,rep,headed=False): self.rep=rep; rep.setdefault("sites",{}); self.pw=self.br=None; self.ctx={}; self.pg={}; self.headed=headed
    def st(self,sid): return self.rep["sites"].setdefault(sid,{"status":"pending","requests":0,"errors":[],"http":[],"started_at":iso_u()})
    def start(self):
        from playwright.sync_api import sync_playwright
        self.pw=sync_playwright().start()
        self.br=self.pw.chromium.launch(headless=not self.headed,args=["--disable-dev-shm-usage","--no-sandbox","--disable-blink-features=AutomationControlled"])
    def page(self,sid):
        if sid in self.pg: return self.pg[sid]
        c=self.br.new_context(viewport={"width":390,"height":844},device_scale_factor=2,is_mobile=True,has_touch=True,locale="ar-EG",timezone_id="Africa/Cairo",user_agent=UA,extra_http_headers={"Accept-Language":"ar,en;q=0.9"})
        c.set_default_timeout(30000); p=c.new_page(); self.ctx[sid]=c; self.pg[sid]=p; return p
    def ctx_(self,sid): self.page(sid); return self.ctx[sid]
    def req(self,sid,url,headers=None,retries=2,timeout=20000,raw=False):
        st=self.st(sid); last=None
        for a in range(retries+1):
            st["requests"]+=1
            try:
                r=self.ctx_(sid).request.get(url,headers=headers or {},timeout=timeout); s=r.status; body=r.text()
                if len(st["http"])<80: st["http"].append({"u":url.split("?")[0][-90:],"s":s,"a":a+1})
                if s<400:
                    if raw: return body
                    try: return json.loads(body)
                    except ValueError: return {"_text":body[:2000]}
                last=f"http_{s}"
                if s in (401,403,404,410,429): break
            except Exception as e: last=f"{type(e).__name__}: {str(e)[:120]}"
            if a<retries: pause(.8,1.8)
        st["errors"]=(st["errors"]+[f"req {url[:110]} -> {last}"])[-20:]
        if st["status"]=="pending": st["status"]="error"
        return {} if raw else None
    def goto(self,sid,url,retries=1,timeout=45000):
        st=self.st(sid); page=self.page(sid); last=None
        for a in range(retries+1):
            st["requests"]+=1
            try:
                r=page.goto(url,wait_until="domcontentloaded",timeout=timeout); s=r.status if r else None; pause(1,2.2)
                if s and s<400:
                    try: head=((page.title() or "")+" "+(page.inner_text("body") or "")[:1500]).lower()
                    except Exception: head=""
                    if any(m in head for m in ("just a moment","attention required","access denied","verify you are human","cf-challenge","captcha","cloudflare")):
                        st["errors"].append(f"blocked:{url[:90]}"); st["status"]="blocked"; return None
                    return page
                last=f"http_{s}"
                if len(st["http"])<80: st["http"].append({"u":url[:90],"s":s,"a":a+1})
            except Exception as e: last=f"{type(e).__name__}: {str(e)[:120]}"
            if a<retries: pause(1,2)
        st["errors"].append(f"goto {url[:110]} -> {last}")
        if st["status"]=="pending": st["status"]="blocked" if (last and "http_403" in last) else "error"
        return None
    def close(self):
        try:
            if self.br: self.br.close()
        except Exception: pass
        try:
            if self.pw: self.pw.stop()
        except Exception: pass

def load_sites(S,rep):
    saved=lj(SITESF,{}); saved=saved if isinstance(saved,dict) else {}
    sites={s[0]:{"id":s[0],"name":s[1],"url":s[2],"kind":s[3],"live":s[4],"game":s[5],"stats":s[6],"results":s[7],"standings":s[8],"origin":"builtin"} for s in SITES}
    def add(url,origin):
        host=re.sub(r"^https?://","",str(url).strip()).split("/")[0].lower()
        if not host or "." not in host or any(host==b or host.endswith("."+b) for b in BLOCK): return
        sid=re.sub(r"[^a-z0-9]+","_",host).strip("_")
        if sid and sid not in sites: sites[sid]={"id":sid,"name":host,"url":f"https://{host}/","kind":"html","origin":origin}
    src=lj(SRC,{})
    for r in (src.get("sources") if isinstance(src,dict) else []) or []:
        if isinstance(r,dict) and r.get("kind")=="site": add(r.get("url"),"sources.json")
    for r in saved.get("discovered") or []:
        if isinstance(r,dict): add(r.get("url"),r.get("origin") or "discovered")
    for raw in (os.environ.get("SPORTS_SITES_EXTRA") or "").split(","):
        if raw.strip(): add(raw.strip(),"env")
    new=[]
    try:
        pg=S.goto("discovery","https://html.duckduckgo.com/html/?q="+urllib.parse.quote("live football scores results all matches today"),retries=0,timeout=25000)
        if pg:
            hrefs=pg.evaluate("()=>[...document.querySelectorAll('a[href]')].map(a=>a.href).slice(0,250)") or []
            hosts=[]
            for h in hrefs:
                m=re.match(r"https?://([^/]+)/?",str(h))
                if not m: continue
                host=m.group(1).lower().split(":")[0].replace("www.","")
                if "." not in host or host in hosts or any(host==b or host.endswith("."+b) for b in BLOCK): continue
                if not re.search(r"\.(com|net|org|tv|io|co|info|me|app|score|live|football)$",host): continue
                hosts.append(host)
            for host in hosts[:12]:
                sid=re.sub(r"[^a-z0-9]+","_",host).strip("_")
                if sid and sid not in sites:
                    sites[sid]={"id":sid,"name":host,"url":f"https://{host}/","kind":"html","origin":"search"}; new.append(host)
            S.st("discovery")["status"]="ok"
        else: S.st("discovery")["status"]="blocked"
    except Exception as e: S.st("discovery")["errors"].append(f"{type(e).__name__}: {str(e)[:120]}")
    lst=list(sites.values())
    try:
        wj(SITESF,{"updated_at":iso_u(),"count":len(lst),"builtin_count":len(SITES),"discovered":[{"id":s["id"],"name":s.get("name"),"url":s.get("url"),"origin":s.get("origin")} for s in lst if s.get("origin")!="builtin"],"new_this_run":new,"sites":[{"id":s["id"],"url":s["url"],"kind":s.get("kind")} for s in lst]})
    except Exception: pass
    rep["sites_registry"]={"total":len(lst),"new_discovered":new}
    return lst

def lcom(e):
    x=e.get("lineups_365"); return isinstance(x,dict) and (x.get("home") or 0)>=11 and (x.get("away") or 0)>=11
def side365(comp,members,en):
    lu=comp.get("lineups") if isinstance(comp.get("lineups"),dict) else {}; st,be=[],[]
    for m in lu.get("members") or []:
        if not isinstance(m,dict) or m.get("status") not in (1,2): continue
        mid=m.get("id"); info=members.get(mid) or {}; pos=m.get("position") or {}; role=m.get("formation") or {}; yd=m.get("yardFormation") or {}
        row={"id":mid,"athlete_id":info.get("athleteId"),"name":ct(en.get(mid)) or ct(info.get("name")),"name_ar":ct(info.get("name")),"number":info.get("jerseyNumber"),"position":ct(pos.get("shortName")),"position_ar":ct(pos.get("name")),"role":ct(role.get("shortName")),"line":yd.get("line"),"field_position":yd.get("fieldPosition"),"rating":m.get("ranking"),"image":None}
        (st if m.get("status")==1 else be).append(row)
    return {"team":ct(comp.get("name")),"formation":ct(lu.get("formation")),"status":ct(lu.get("status")),"starters":st,"bench":be}
def app_line(L,gid,home,away,src,proof,status,nowi):
    games=L.setdefault("games",{}); cur=games.get(gid) if isinstance(games.get(gid),dict) else {}
    if not (home.get("starters") or away.get("starters")): return False
    ho=((cur.get("home") or {}).get("starters") or []) if isinstance(cur.get("home"),dict) else []
    ao=((cur.get("away") or {}).get("starters") or []) if isinstance(cur.get("away"),dict) else []
    if len(ho)>=11 and len(home.get("starters") or [])<11: home=cur.get("home") or home
    if len(ao)>=11 and len(away.get("starters") or [])<11: away=cur.get("away") or away
    def _keep_images(new_side, old_side):
        old_by = {}
        if isinstance(old_side, dict):
            for bk in ("starters", "bench"):
                for pl in old_side.get(bk) or []:
                    if isinstance(pl, dict) and (pl.get("id") or pl.get("athlete_id")):
                        old_by[str(pl.get("id") or pl.get("athlete_id"))] = pl
        if isinstance(new_side, dict):
            for bk in ("starters", "bench"):
                for pl in new_side.get(bk) or []:
                    if not isinstance(pl, dict):
                        continue
                    pid = str(pl.get("id") or pl.get("athlete_id") or "")
                    old_pl = old_by.get(pid) or {}
                    if not pl.get("image") and old_pl.get("image"):
                        pl["image"] = old_pl.get("image")
                    if not pl.get("name") and old_pl.get("name"):
                        pl["name"] = old_pl.get("name")
                    if not pl.get("number") and old_pl.get("number"):
                        pl["number"] = old_pl.get("number")
                    if not pl.get("position") and old_pl.get("position"):
                        pl["position"] = old_pl.get("position")
    _keep_images(home, cur.get("home"))
    _keep_images(away, cur.get("away"))
    games[gid]={"status":status or cur.get("status"),"home":home,"away":away,"has_lineups":len(home.get("starters") or [])>=11 and len(away.get("starters") or [])>=11,"checked_at":nowi,"source":src,"proof":proof}
    return True
def app_fields(e,f,src,proof):
    n=0
    for k in ("referee","referee_ar","venue","venue_ar","commentator","commentator_ar"):
        v=ct(f.get(k))
        if v and not e.get(k): e[k]=v; e.setdefault("field_sources",{})[k]=src; n+=1; (e.setdefault("field_proofs",{}).__setitem__(k,proof) if proof else None)
    at=f.get("attendance")
    if isinstance(at,(int,float)) and at>0 and not e.get("attendance"): e["attendance"]=int(at); e.setdefault("field_sources",{})["attendance"]=src; n+=1
    if f.get("lineup") and isinstance(f["lineup"],dict) and ((f["lineup"].get("home") or 0)>=11 or (f["lineup"].get("away") or 0)>=11):
        e["lineups_365"]=f["lineup"]; e["lineup_source"]=src; e.setdefault("field_sources",{})["lineups_365"]=src; n+=1
        if (f["lineup"].get("home") or 0)>=11 and (f["lineup"].get("away") or 0)>=11: e["lineups_available"]=True
    if f.get("fotmob_id") and not e.get("fotmob_id"): e["fotmob_id"]=f["fotmob_id"]
    return n

def events365(game,mnames):
    sides={}
    for s in ("home","away"):
        cid=(game.get(s+"Competitor") or {}).get("id")
        if isinstance(cid,int) and not isinstance(cid,bool): sides[cid]=s
    goals,cards,subs,raw=[],[],[],[]
    for ev in game.get("events") or []:
        if not isinstance(ev,dict): continue
        kind=ev.get("eventType") if isinstance(ev.get("eventType"),dict) else {}; tn=(kind.get("name") or "").strip(); et=EVT.get(tn.lower())
        if not et: continue
        side=sides.get(ev.get("competitorId"))
        if side is None: continue
        pid=ev.get("playerId"); pl=mnames.get(pid); sub=(kind.get("subTypeName") or "").strip() or None; minute=num(ev.get("gameTime")); added=num(ev.get("addedTime"))
        if et=="goal" and sub:
            if "penalty" in sub.lower(): et="penalty"
            elif "own" in sub.lower(): et="own_goal"
        extra=[mnames.get(x) for x in ev.get("extraPlayers") or [] if mnames.get(x)]
        raw.append({"minute":minute,"added_time":added,"side":side,"type":et,"detail":sub,"player":pl,"player_id":pid if isinstance(pid,int) else None,"related":extra or None})
        if et in ("goal","penalty","own_goal"):
            goals.append({"minute":minute,"added_time":added,"team":side,"player":pl,"player_id":pid if isinstance(pid,int) else None,"assist":extra[0] if extra else None,"penalty":et=="penalty","own_goal":et=="own_goal"})
        elif et in ("yellow_card","red_card","second_yellow"):
            cards.append({"minute":minute,"added_time":added,"team":side,"player":pl,"player_id":pid if isinstance(pid,int) else None,"card":"yellow" if et=="yellow_card" else "red" if et=="red_card" else "second_yellow"})
        elif et=="substitution":
            subs.append({"minute":minute,"added_time":added,"team":side,"player":pl,"player_id":pid if isinstance(pid,int) else None,"with":extra[0] if extra else None})
    key=lambda x:(x.get("minute") or 0,x.get("added_time") or 0)
    goals.sort(key=key); cards.sort(key=key); subs.sort(key=key); raw.sort(key=key)
    return goals,cards,subs,raw,sides
def stats365(payload,sides):
    if not isinstance(payload,dict) or not isinstance(payload.get("statistics"),list): return None
    out={"home":{},"away":{}}; found=False
    for r in payload["statistics"]:
        if not isinstance(r,dict): continue
        f=STATF.get((r.get("name") or "").strip().lower()); side=sides.get(r.get("competitorId")); v=num(r.get("value"))
        if f is None or side is None or v is None: continue
        out[side][f]=v; found=True
    if not found: return None
    out["source"]="browser-365scores"; out["updated_at"]=iso_u(); return out
def mrow(g):
    h=g.get("homeCompetitor") or {}; a=g.get("awayCompetitor") or {}; hs,as_=h.get("score"),a.get("score")
    return {"game_id":g.get("id"),"home":ct(h.get("name")),"away":ct(a.get("name")),"home_score":int(hs) if isinstance(hs,(int,float)) and hs>=0 else None,"away_score":int(as_) if isinstance(as_,(int,float)) and as_>=0 else None,"kickoff":g.get("startTime"),"status":"live" if g.get("statusGroup")==3 else "finished" if g.get("statusGroup")==4 else "scheduled","competition":ct(g.get("competitionDisplayName")),"round":g.get("roundNum")}
