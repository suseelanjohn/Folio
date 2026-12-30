"""Folio local pilot server. Python 3.10+, standard library only."""
import argparse, base64, hashlib, hmac, json, os, secrets, sqlite3, time
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DB = Path(os.environ.get("FOLIO_DB", ROOT / "folio.sqlite3"))
STATES = ["Submitted","Assigned","Prepared","Filed","Processing","Ready","Payment review","Paid","Dispatched","Closed"]
COURTS = ["Tirunelveli | MACT","Tirunelveli | Principal District Court","Tirunelveli | Judicial Magistrate Court","Tenkasi | District Court","Thoothukudi | District Court","Kanniyakumari | District Court","Madurai | High Court Bench"]
def now(): return int(time.time()*1000)
def password(p, salt=None):
    salt = salt or secrets.token_hex(16)
    return salt+":"+hashlib.pbkdf2_hmac("sha256",p.encode(),bytes.fromhex(salt),260000).hex()
def verify(p, saved): return hmac.compare_digest(password(p,saved.split(":")[0]),saved)
def fail(msg): raise ValueError(msg)
def need(v,msg):
    if not v: fail(msg)
    return v
def string(d,k,limit=500, required=True):
    v=d.get(k,"")
    if not isinstance(v,str): fail("Invalid "+k)
    v=v.strip()
    if len(v)>limit or (required and not v): fail("Check "+k)
    return v
def conn():
    c=sqlite3.connect(DB,timeout=20)
    c.execute("CREATE TABLE IF NOT EXISTS state (id INTEGER PRIMARY KEY, body TEXT NOT NULL)")
    c.execute("CREATE TABLE IF NOT EXISTS sessions (token TEXT PRIMARY KEY, uid TEXT NOT NULL, expiry INTEGER NOT NULL)")
    return c
def start(admin_password):
    with conn() as c:
        if c.execute("SELECT 1 FROM state WHERE id=1").fetchone(): return
        need(admin_password and len(admin_password)>=12,"Set FOLIO_ADMIN_PASSWORD (12+ characters) for first launch.")
        s={"users":[{"id":"admin","name":"Folio Administrator","email":"admin@folio.local","role":"admin","password":password(admin_password),"active":True}],"courts":COURTS,"jobs":[],"seq":0}
        c.execute("INSERT INTO state VALUES(1,?)",(json.dumps(s),))
def load(c): return json.loads(c.execute("SELECT body FROM state WHERE id=1").fetchone()[0])
def save(c,s): c.execute("UPDATE state SET body=? WHERE id=1",(json.dumps(s),))
def public(u): return {k:v for k,v in u.items() if k!="password"}
def age(j): return max(0,(now()-j["created"])//86400000)
def overdue(j): return j["status"]!="Closed" and age(j)>30
def event(j,u,t):
    j["history"].append({"at":now(),"by":u["name"],"text":t})
def scope(s,u):
    if u["role"]=="applicant": jobs=[j for j in s["jobs"] if j["owner"]==u["id"]]
    elif u["role"]=="agent": jobs=[j for j in s["jobs"] if j.get("agent")==u["id"]]
    else: jobs=s["jobs"]
    jobs=[dict(j,age=age(j),overdue=overdue(j)) for j in jobs]
    # Internal monitoring notes are visible only to staff.
    if u["role"] in ("applicant","agent"):
        jobs=[{k:v for k,v in j.items() if k!="reviews"} for j in jobs]
    visible=[public(x) for x in s["users"]] if u["role"]=="admin" else [{"id":x["id"],"name":x["name"],"role":x["role"]} for x in s["users"] if x["id"]==u["id"] or any(j.get("agent")==x["id"] or j["owner"]==x["id"] for j in jobs)]
    return {"me":public(u),"users":visible,"courts":s["courts"],"jobs":jobs}
def new_user(s,d,role):
    email=string(d,"email",180).lower()
    need("@" in email and not any(x["email"]==email for x in s["users"]),"Use a unique valid email.")
    p=string(d,"password",200)
    need(len(p)>=12,"Password must be at least 12 characters.")
    u={"id":secrets.token_hex(8),"name":string(d,"name",100),"email":email,"role":role,"password":password(p),"active":True}
    if role=="agent":
        courts=d.get("courts",[]); need(isinstance(courts,list) and courts and all(x in s["courts"] for x in courts),"Choose assigned courts.")
        u["courts"]=courts
    s["users"].append(u); return u
def attachments(v):
    if not v: return []
    need(isinstance(v,list) and len(v)<=3,"Maximum three attachments.")
    out=[]
    for a in v:
        name=string(a,"name",120); data=string(a,"data",3000000); typ=string(a,"type",100)
        need(typ in ("application/pdf","image/jpeg","image/png"),"Use PDF, JPEG or PNG.")
        try: raw=base64.b64decode(data,validate=True)
        except Exception: fail("Invalid attachment")
        need(len(raw)<=2000000,"Maximum 2 MB per attachment.")
        need((typ=="application/pdf" and raw.startswith(b"%PDF")) or (typ=="image/jpeg" and raw.startswith(b"\xff\xd8\xff")) or (typ=="image/png" and raw.startswith(b"\x89PNG\r\n\x1a\n")),"File contents do not match type.")
        out.append({"name":name,"type":typ,"data":data})
    return out
def action(s,u,d):
    cmd=string(d,"action",50); role=u["role"]
    if cmd=="create_user":
        need(role=="admin","Admin only."); r=d.get("role"); need(r in ("agent","monitor"),"Invalid role.")
        new_user(s,d,r); return
    if cmd=="add_court":
        need(role=="admin","Admin only."); court=string(d,"court",160); need(court not in s["courts"],"Court already exists."); s["courts"].append(court); return
    if cmd=="create":
        need(role=="applicant","Applicant only.")
        court=string(d,"court"); need(court in s["courts"],"Select a listed court.")
        docs=d.get("docs"); need(isinstance(docs,list) and len(docs) in range(1,11) and all(isinstance(x,str) and 0<len(x)<=100 for x in docs),"Select documents.")
        copies=d.get("copies",1); need(type(copies)==int and 1<=copies<=20,"Copies must be 1–20.")
        delivery=string(d,"delivery"); need(delivery in ("Postal","Physical collection"),"Select delivery.")
        s["seq"]+=1
        j={"id":f"FL-{datetime.now(timezone.utc).year}-{s['seq']:05d}","owner":u["id"],"agent":None,"court":court,"case":string(d,"case",120),"cause":string(d,"cause",200,False),"capacity":string(d,"capacity",100),"docs":docs,"copies":copies,"delivery":delivery,"address":string(d,"address",500,delivery=="Postal"),"notes":string(d,"notes",1000,False),"attachments":attachments(d.get("attachments")),"status":"Submitted","created":now(),"ca":"","expenses":[],"history":[],"reviews":[]}
        event(j,u,"Request submitted"); s["jobs"].insert(0,j); return
    j=next((x for x in s["jobs"] if x["id"]==d.get("id")),None); need(j,"Application not found.")
    is_owner=role=="applicant" and j["owner"]==u["id"]
    is_agent=role=="agent" and j["agent"]==u["id"]
    need(role in ("admin","monitor") or is_owner or is_agent,"Access denied.")
    st=j["status"]
    if cmd=="assign":
        need(role=="admin" and st not in ("Closed","Dispatched"),"Only admin may allocate open, undispatched jobs.")
        a=next((x for x in s["users"] if x["id"]==d.get("agent") and x["role"]=="agent" and x["active"] and j["court"] in x.get("courts",[])),None); need(a,"Select eligible agent.")
        j["agent"]=a["id"]
        if st=="Submitted": j["status"]="Assigned"
        event(j,u,"Allocated to "+a["name"])
    elif cmd=="advance":
        need(is_agent,"Assigned agent only.")
        next_status={"Assigned":"Prepared","Prepared":"Filed","Filed":"Processing","Processing":"Ready"}.get(st)
        need(next_status,"No permitted advance.")
        if next_status=="Filed":
            j["ca"]=string(d,"ca",100); j["filingProof"]=attachments(d.get("attachments"))
        if next_status=="Ready":
            need(j["expenses"],"Record final expenses first (zero-cost line allowed).")
            j["readyProof"]=attachments(d.get("attachments")); j["readyAt"]=now()
        j["status"]=next_status; event(j,u,next_status)
    elif cmd=="note":
        need(is_agent or role=="admin","Assigned agent or admin only."); need(st!="Closed","Job closed.")
        event(j,u,string(d,"note",500))
    elif cmd=="expense":
        need(is_agent and st in ("Assigned","Prepared","Filed","Processing"),"Expenses locked once copy is ready.")
        amount=d.get("amount"); need(type(amount) in (float,int) and 0<=amount<=1000000,"Invalid amount.")
        j["expenses"].append({"name":string(d,"name",120),"amount":round(amount,2),"proof":attachments(d.get("attachments")),"at":now()}); event(j,u,"Expense recorded")
    elif cmd=="payment":
        need(is_owner and st=="Ready","Payment reference accepted only after copies ready.")
        j["paymentRef"]=string(d,"reference",150); j["status"]="Payment review"; event(j,u,"Payment reference submitted for verification")
    elif cmd=="payment_check":
        need(role=="admin" and st=="Payment review","Admin verifies payments.")
        accepted=d.get("accepted") is True
        j["status"]="Paid" if accepted else "Ready"; event(j,u,"Payment manually verified" if accepted else "Payment reference rejected: "+string(d,"reason",300))
    elif cmd=="dispatch":
        need(is_agent and st=="Paid","Dispatch requires verified payment.")
        j["tracking"]=string(d,"tracking",250); j["dispatchProof"]=attachments(d.get("attachments")); j["status"]="Dispatched"; event(j,u,"Copies dispatched / available for collection")
    elif cmd=="close":
        need(is_owner and st=="Dispatched","Applicant confirms receipt only after dispatch.")
        j["status"]="Closed"; j["closedAt"]=now(); event(j,u,"Applicant confirmed complete receipt")
    elif cmd=="rate":
        need(is_owner and st=="Closed" and "rating" not in j,"One review per closed request.")
        rating=d.get("rating"); need(type(rating)==int and 1<=rating<=5,"Rating 1–5 required.")
        j["rating"]={"stars":rating,"comment":string(d,"comment",500,False)}; event(j,u,"Applicant submitted review")
    elif cmd=="review":
        need(role in ("admin","monitor") and overdue(j),"Review only open applications older than 30 days.")
        j["reviews"].append({"at":now(),"by":u["name"],"reason":string(d,"reason",100),"note":string(d,"note",500),"followup":string(d,"followup",30)}); event(j,u,"Monitoring review recorded")
    elif cmd=="issue":
        need(is_owner and st!="Closed","Applicant may report issues on open requests.")
        event(j,u,"Applicant issue: "+string(d,"note",500))
    else: fail("Unknown action.")

class Handler(BaseHTTPRequestHandler):
    def log_message(self,fmt,*args): print("%s %s"%(self.address_string(),fmt%args))
    def response(self,status,data,ctype="application/json"):
        b=json.dumps(data,ensure_ascii=False).encode() if ctype=="application/json" else data
        self.send_response(status); self.send_header("Content-Type",ctype); self.send_header("Content-Length",str(len(b))); self.send_header("Cache-Control","no-store"); self.send_header("X-Content-Type-Options","nosniff"); self.send_header("Referrer-Policy","no-referrer"); self.end_headers(); self.wfile.write(b)
    def auth(self,c,s):
        token=self.headers.get("Authorization","").removeprefix("Bearer ")
        row=c.execute("SELECT uid FROM sessions WHERE token=? AND expiry>?",(hashlib.sha256(token.encode()).hexdigest(),now())).fetchone()
        return next((u for u in s["users"] if row and u["id"]==row[0] and u["active"]),None)
    def do_GET(self):
        if self.path=="/api/state":
            with conn() as c:
                s=load(c); u=self.auth(c,s)
                self.response(200,scope(s,u)) if u else self.response(401,{"error":"Please sign in."})
            return
        files={"/":("index.html","text/html; charset=utf-8"),"/index.html":("index.html","text/html; charset=utf-8"),"/style.css":("style.css","text/css; charset=utf-8"),"/app.js":("app.js","application/javascript; charset=utf-8")}
        if self.path not in files: self.response(404,{"error":"Not found"}); return
        f,t=files[self.path]; self.response(200,(ROOT/"static"/f).read_bytes(),t)
    def do_POST(self):
        try:
            size=int(self.headers.get("Content-Length","0")); need(0<size<=10000000,"Request too large or empty.")
            d=json.loads(self.rfile.read(size)); need(isinstance(d,dict),"Invalid request.")
            with conn() as c:
                c.execute("BEGIN IMMEDIATE")
                s=load(c)
                if self.path in ("/api/login","/api/register"):
                    if self.path.endswith("register"): u=new_user(s,d,"applicant"); save(c,s)
                    else:
                        email=string(d,"email",180).lower(); p=string(d,"password",200)
                        u=next((x for x in s["users"] if x["email"]==email and x["active"]),None)
                        if not u or not verify(p,u["password"]):
                            self.response(401,{"error":"Invalid email or password."}); return
                    token=secrets.token_urlsafe(32); c.execute("DELETE FROM sessions WHERE expiry<=?",(now(),)); c.execute("INSERT INTO sessions VALUES(?,?,?)",(hashlib.sha256(token.encode()).hexdigest(),u["id"],now()+86400000*7)); c.commit()
                    self.response(200,dict(scope(s,u),token=token)); return
                u=self.auth(c,s)
                if not u: self.response(401,{"error":"Please sign in."}); return
                if self.path=="/api/logout":
                    token=self.headers.get("Authorization","").removeprefix("Bearer "); c.execute("DELETE FROM sessions WHERE token=?",(hashlib.sha256(token.encode()).hexdigest(),)); c.commit(); self.response(200,{"ok":True}); return
                need(self.path=="/api/action","Unknown endpoint.")
                action(s,u,d); save(c,s); c.commit(); self.response(200,scope(s,u))
        except (ValueError,TypeError,KeyError) as e: self.response(400,{"error":str(e)})
        except Exception as e: print("Server error:",repr(e)); self.response(500,{"error":"Server error. Check server console."})
if __name__=="__main__":
    ap=argparse.ArgumentParser(); ap.add_argument("--host",default="127.0.0.1"); ap.add_argument("--port",type=int,default=8080); args=ap.parse_args()
    start(os.environ.get("FOLIO_ADMIN_PASSWORD")); print(f"Folio: http://{args.host}:{args.port}"); ThreadingHTTPServer((args.host,args.port),Handler).serve_forever()
