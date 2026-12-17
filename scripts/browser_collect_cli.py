#!/usr/bin/env python3
import argparse, sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from browser_sports_collect import *  # noqa
from browser_sports_runner import run_details  # noqa

def snap365(S):
    hd={"Accept":"application/json, text/plain, */*","Referer":"https://www.365scores.com/","Origin":"https://www.365scores.com"}
    p=S.req("365scores",f"{API}/games/allscores/?{AP}&sports=1",headers=hd,retries=0,timeout=12000); out={}
    if not isinstance(p,dict): return out
    for g in p.get("games") or []:
        if not isinstance(g,dict) or g.get("id") is None: continue
        h,a=g.get("homeCompetitor") or {},g.get("awayCompetitor") or {}; gt=g.get("gameTime"); mn=int(gt) if isinstance(gt,(int,float)) and gt>=0 else None; hs,as_=h.get("score"),a.get("score"); grp=g.get("statusGroup"); st="live" if grp==3 else "finished" if grp==4 else "scheduled"
        out[str(g["id"])]={"game_id":str(g["id"]),"home_name":ct(h.get("name")),"away_name":ct(a.get("name")),"status":st,"status_group":grp,"status_text":ct(g.get("statusText")),"minute":mn,"added_time":g.get("addedTime") if isinstance(g.get("addedTime"),(int,float)) else None,"clock_display":ct(g.get("gameTimeDisplay")),"score_home":int(hs) if isinstance(hs,(int,float)) and hs>=0 and grp!=2 else None,"score_away":int(as_) if isinstance(as_,(int,float)) and as_>=0 and grp!=2 else None,"kickoff":g.get("startTime"),"source":"365scores","fetched_at":iso_u()}
    return out
def snapfm(S,day):
    from browser_sports_runner import fm_headers, fm_nodes, fm_name
    path="/api/data/matches"; q=f"date={day.strftime('%Y%m%d')}&timezone=Africa/Cairo&ccode3=EGY"; h=fm_headers(S,path+"?"+q); p=S.req("fotmob","https://www.fotmob.com"+path+"?"+q,headers=h or None,retries=0,timeout=12000); rows=[]
    if not isinstance(p,dict): return rows
    ns=[]; fm_nodes(p,ns)
    for nd in ns:
        h_,a_=fm_name(nd.get("home")),fm_name(nd.get("away")); s=nd.get("status") if isinstance(nd.get("status"),dict) else {}; m=re.search(r"(\d+)\s*[-–:]\s*(\d+)",str(s.get("scoreStr") or "")); rs=((s.get("reason") or {}).get("short") or (s.get("reason") or {}).get("long") or "") if isinstance(s.get("reason"),dict) else ""
        lt=s.get("liveTime") if isinstance(s.get("liveTime"),dict) else {}; mr=lt.get("short") or lt.get("long"); mm=re.search(r"(\d+)",str(mr)) if mr else None
        st="finished" if str(rs).upper() in ("FT","AET","PEN") else "live" if rs and str(rs).upper() not in ("NS","NOT STARTED","TBD") else "scheduled"
        rows.append({"game_id":None,"home_name":h_,"away_name":a_,"kickoff":nd.get("utcTime") or s.get("utcTime"),"status":st,"status_text":rs or None,"minute":int(mm.group(1)) if mm else None,"score_home":int(m.group(1)) if m else None,"score_away":int(m.group(2)) if m else None,"source":"fotmob","fotmob_id":str(nd.get("id")),"fetched_at":iso_u()})
    return rows
def snap_pt(S,site,entries):
    pg=S.goto(site["id"],site["url"],retries=0,timeout=25000)
    if not pg: return []
    try: txt=pg.inner_text("body") or ""
    except Exception: return []
    low=txt.lower(); rows=[]
    for e in entries:
        hn=[n for n in names(e,"home") if len(n)>=3]; an=[n for n in names(e,"away") if len(n)>=3]
        if not hn or not an: continue
        for h_ in hn:
            idx=low.find(h_.lower())
            if idx<0: continue
            w=txt[max(0,idx-60):idx+360]; wl=w.lower()
            if not any(a_.lower() in wl for a_ in an): continue
            m=re.search(r"(\d{1,2})\s*[-–:]\s*(\d{1,2})",w)
            if not m: continue
            mm=re.search(r"(\d{1,3})\s*(?:'|’|د\b|دقيقة)",w); minute=int(mm.group(1)) if mm else None
            fin=any(x in wl for x in ("انتهت","نهاية المباراة","full time","ft")); live=any(x in wl for x in ("الشوط","مباشر","live","half time","ht","شوط"))
            st="finished" if fin else "live" if (live or minute is not None) else None
            if not st: continue
            rows.append({"game_id":str(e.get("game_id")) if e.get("game_id") is not None else None,"home_name":h_,"away_name":an[0],"status":st,"status_text":"انتهت" if fin else "مباشر","minute":minute,"score_home":int(m.group(1)),"score_away":int(m.group(2)),"source":site["id"],"fetched_at":iso_u()}); break
    return rows
def merge_tick(store,rec,key):
    cur=store.get(key)
    if cur is None: rec=dict(rec); rec["sources"]=[rec.get("source")]; store[key]=rec; return
    ot=piso(cur.get("fetched_at")) or dt.datetime.min.replace(tzinfo=dt.timezone.utc); nt=piso(rec.get("fetched_at")) or dt.datetime.min.replace(tzinfo=dt.timezone.utc)
    srcs=set(cur.get("sources") or []); srcs.add(rec.get("source"))
    if nt>=ot and (rec.get("source")=="365scores" or nt>ot):
        m=dict(rec); m["sources"]=sorted(s for s in srcs if s)
        for k in ("score_home","score_away","minute","status_text","clock_display"):
            if m.get(k) is None and cur.get(k) is not None and m.get("status")!="scheduled": m[k]=cur.get(k)
        store[key]=m
    else: cur["sources"]=sorted(s for s in srcs if s)
def map_tick(rec,entries):
    gid=rec.get("game_id")
    if gid:
        for e in entries:
            if str(e.get("game_id"))==str(gid): return e
    h,a=rec.get("home_name"),rec.get("away_name")
    if not h or not a: return None
    hits=[e for e in entries if (side_ok(names(e,"home"),[h]) and side_ok(names(e,"away"),[a])) or (side_ok(names(e,"home"),[a]) and side_ok(names(e,"away"),[h]))]
    return hits[0] if len(hits)==1 else None
def git_push(files,msg,rep):
    try:
        subprocess.run(["git","config","user.name","saqoula-bot"],check=True,capture_output=True); subprocess.run(["git","config","user.email","actions@users.noreply.github.com"],check=True,capture_output=True)
        subprocess.run(["git","add",*files],check=True,capture_output=True)
        if subprocess.run(["git","diff","--cached","--quiet"]).returncode==0: return False
        subprocess.run(["git","commit","-m",msg],check=True,capture_output=True)
        for _ in range(3):
            if subprocess.run(["git","pull","--rebase","--autostash","origin","main"],capture_output=True).returncode!=0:
                subprocess.run(["git","rebase","--abort"],capture_output=True); subprocess.run(["git","fetch","origin","main"],capture_output=True)
                if subprocess.run(["git","merge","--no-edit","-X","theirs","origin/main"],capture_output=True).returncode!=0:
                    subprocess.run(["git","merge","--abort"],capture_output=True); time.sleep(3); continue
            if subprocess.run(["git","push","origin","HEAD:main"],capture_output=True).returncode==0: return True
            time.sleep(4)
        rep.setdefault("push_errors",[]).append("push failed after 3 attempts")
    except Exception as e: rep.setdefault("push_errors",[]).append(f"{type(e).__name__}: {str(e)[:120]}")
    return False

def run_ticks(args):
    now=now_c(); tz=now.tzinfo; t0=time.time(); end=t0+max(.2,args.duration_minutes)*60; rep={"started_at":iso_u(),"mode":"ticks","favorite_interval_s":args.favorite_interval,"others_interval_s":args.others_interval,"duration_minutes":args.duration_minutes,"sites":{}}; S=Sess(rep,args.headed)
    fx=lj(FIX,None)
    if not isinstance(fx,dict) or not isinstance(fx.get("matches"),list): print("fixtures.json missing"); return 1
    entries=fx["matches"]; bsites={s[0]:{"id":s[0],"url":s[2],"kind":s[3]} for s in SITES}
    tracked=[]; favs=[]
    for e in entries:
        ko=piso(e.get("kickoff"))
        if not ko: continue
        dmin=(ko.astimezone(tz)-now).total_seconds()/60; st=str(e.get("status") or "").lower(); fv=fav_entry(e); near=(-180<=dmin<=45) or st in ("live","halftime")
        if near or (fv and -180<=dmin<=180):
            tracked.append(e)
            if fv: favs.append(e)
    favids={str(e.get("game_id")) for e in favs}; rep["tracked"]=len(tracked); rep["favorites"]=[{"game_id":e.get("game_id"),"match":f"{e.get('home')} x {e.get('away')}","kickoff":e.get("kickoff")} for e in favs]; rep["tracked_matches"]=[{"game_id":e.get("game_id"),"match":f"{e.get('home')} x {e.get('away')}","kickoff":e.get("kickoff"),"favorite":fav_entry(e)} for e in tracked]
    print(f"ticks: {len(tracked)} tracked ({len(favs)} favorites) for {args.duration_minutes} min",flush=True)
    store={}; cycles=fp=op=pushes=0; spolls={}; dirty=False; last_o=0.0; last_site=0.0; last_push=time.time(); cursor=0; idle=0
    htmls=[s for s in bsites.values() if s["kind"]=="html" and s["id"]!="ysscores"]
    def apply(recs):
        nonlocal dirty
        n=0
        for r in recs:
            e=map_tick(r,tracked)
            if e is None: continue
            k=str(e.get("game_id")); r=dict(r); r["game_id"]=k; merge_tick(store,r,k); dirty=True; n+=1
        return n
    def publish(force=False):
        nonlocal dirty,pushes
        if not store and not force: return
        nu=now_u(); ni=iso_u(nu); out={}; touch=False
        for e in tracked:
            k=str(e.get("game_id")); r=store.get(k)
            if not r: continue
            fv=k in favids; ft=piso(r.get("fetched_at")); age=(nu-ft.astimezone(dt.timezone.utc)).total_seconds() if ft else 9999; stale=age>(15 if fv else 45)
            row={"key":f"{e.get('home')} x {e.get('away')}","status":r.get("status") or "scheduled","status_group":r.get("status_group"),"status_text":r.get("status_text"),"score_home":r.get("score_home"),"score_away":r.get("score_away"),"minute":r.get("minute"),"added_time":r.get("added_time"),"clock_display":r.get("clock_display"),"last_event":r.get("last_event"),"home_name":r.get("home_name"),"away_name":r.get("away_name"),"kickoff":e.get("kickoff"),"favorite":fv,"stale":stale,"sources":r.get("sources") or [],"fetched_at":r.get("fetched_at"),"updated_at":ni}
            out[k]=row
            if row["status"] in ("live","finished") and not stale:
                ch=False
                if e.get("status")!=row["status"]: e["status"]=row["status"]; ch=True
                if row["score_home"] is not None and e.get("home_score")!=row["score_home"]: e["home_score"]=row["score_home"]; ch=True
                if row["score_away"] is not None and e.get("away_score")!=row["score_away"]: e["away_score"]=row["score_away"]; ch=True
                if row["minute"] is not None and e.get("minute")!=row["minute"]: e["minute"]=row["minute"]; ch=True
                if ch: e["live_source"]=",".join(row["sources"]); e["live_updated_at"]=ni; touch=True
        payload={"updated_at":ni,"source_read_utc":ni,"source":"browser:"+",".join(sorted({s for r in out.values() for s in (r.get("sources") or [])})),"count":len(out),"favorites_interval_s":args.favorite_interval,"others_interval_s":args.others_interval,"favorites_count":sum(1 for r in out.values() if r.get("favorite")),"live_count":sum(1 for r in out.values() if r.get("status")=="live"),"matches":out}
        wj(TICKS,payload,True); files=["docs/data/live_ticks.json","docs/data/browser_sports_ticks_report.json"]
        if touch: fx["live_ticks_updated_at"]=ni; wj(FIX,fx); files.append("docs/data/fixtures.json")
        rep["last_tick"]={"at":ni,"tracked":len(out),"live":payload["live_count"],"favorites":payload["favorites_count"],"cycles":cycles,"favorite_polls":fp,"other_polls":op,"site_polls":spolls}; rep["elapsed_s"]=round(time.time()-t0,1); wj(TREP,rep)
        if args.push_every and not args.no_push:
            if git_push(files,f"browser ticks: live scores ({ni}) [{len(out)} matches]",rep): pushes+=1
            rep["pushes"]=pushes; wj(TREP,rep)
        dirty=False
    try:
        S.start()
        while time.time()<end:
            cycles+=1; nowm=time.time(); hot=False
            for e in tracked:
                if str(e.get("status") or "").lower() in ("live","halftime"): hot=True; break
                ko=piso(e.get("kickoff"))
                if ko and -200<=(ko.astimezone(tz)-now_c()).total_seconds()/60<=30: hot=True; break
            if not hot:
                idle+=1
                if args.exit_when_idle and idle>=2:
                    if cycles==1 or not store: apply(list(snap365(S).values())); publish(True)
                    rep["exit_reason"]="idle_no_matches"; break
            else: idle=0
            fhot=False
            for fe in favs:
                if str(fe.get("status") or "").lower() in ("live","halftime"): fhot=True; break
                ko=piso(fe.get("kickoff"))
                if ko and -200<=(ko.astimezone(tz)-now_c()).total_seconds()/60<=15: fhot=True; break
            nf=S.__dict__.setdefault("_nf",0.0)
            if favs and fhot and nowm>=nf:
                recs=list(snap365(S).values()); spolls["365scores"]=spolls.get("365scores",0)+1
                if cycles%5==1: recs+=snapfm(S,now_c().date()); spolls["fotmob"]=spolls.get("fotmob",0)+1
                apply(recs); fp+=1; S.__dict__["_nf"]=time.time()+random.uniform(max(1,args.favorite_interval-.4),args.favorite_interval+.4)
            if nowm-last_o>=args.others_interval:
                recs=list(snap365(S).values()); spolls["365scores"]=spolls.get("365scores",0)+1; apply(recs)
                if nowm-S.__dict__.setdefault("_lys",0.0)>=20:
                    apply(snap_pt(S,bsites["ysscores"],tracked)); spolls["ysscores"]=spolls.get("ysscores",0)+1; S.__dict__["_lys"]=time.time()
                if nowm-S.__dict__.setdefault("_lfm",0.0)>=20:
                    apply(snapfm(S,now_c().date())); spolls["fotmob"]=spolls.get("fotmob",0)+1; S.__dict__["_lfm"]=time.time()
                last_o=nowm; op+=1
            if nowm-last_site>=30 and htmls:
                site=htmls[cursor%len(htmls)]; cursor+=1; apply(snap_pt(S,site,tracked)); spolls[site["id"]]=spolls.get(site["id"],0)+1; last_site=nowm; pause(.4,.9)
            if dirty and (not args.push_every or nowm-last_push>=args.push_every): publish()
            elif cycles%20==0: rep["cycles_running"]=cycles; wj(TREP,rep)
            time.sleep(.05 if (favs and time.time()>=S.__dict__.get("_nf",0.0)) else .25)
    except Exception as e:
        rep["fatal"]=f"{type(e).__name__}: {str(e)[:300]}"; rep["trace"]=traceback.format_exc()[-1200:]; print("ERROR ticks:",rep["fatal"],flush=True)
    finally:
        try: publish(True)
        except Exception as e: rep["final_publish_error"]=f"{type(e).__name__}: {str(e)[:200]}"
        S.close()
    rep.update({"finished_at":iso_u(),"cycles":cycles,"favorite_polls":fp,"other_polls":op,"site_polls":spolls,"pushes":pushes,"ticks_matches":len(store),"elapsed_s":round(time.time()-t0,1)}); wj(TREP,rep)
    print("TICKS SUMMARY "+json.dumps({"tracked":len(tracked),"favorites":len(favs),"cycles":cycles,"favorite_polls":fp,"other_polls":op,"matches_with_ticks":len(store),"pushes":pushes,"site_polls":spolls},ensure_ascii=False),flush=True)
    return 0

def main():
    ap=argparse.ArgumentParser(); sub=ap.add_subparsers(dest="mode",required=True)
    d=sub.add_parser("details"); d.add_argument("--max-matches",type=int,default=12); d.add_argument("--max-html-sites",type=int,default=18); d.add_argument("--time-budget-minutes",type=float,default=15.0); d.add_argument("--headed",action="store_true")
    t=sub.add_parser("ticks"); t.add_argument("--duration-minutes",type=float,default=50.0); t.add_argument("--favorite-interval",type=float,default=2.5); t.add_argument("--others-interval",type=float,default=10.0); t.add_argument("--push-every",type=float,default=30.0); t.add_argument("--exit-when-idle",action="store_true"); t.add_argument("--no-push",action="store_true"); t.add_argument("--headed",action="store_true")
    a=ap.parse_args(); return run_details(a) if a.mode=="details" else run_ticks(a)

if __name__=="__main__": sys.exit(main())
