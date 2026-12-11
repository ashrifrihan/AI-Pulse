"""Personal AI Pulse companion; only sanitized rate-limit snapshots leave this process."""
import argparse, re, hmac, json, math, os, queue, secrets, shutil, subprocess, threading, time, hashlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
HOME=Path.home()/'.ai-pulse'

def number(x):
    return x if isinstance(x,(int,float)) and not isinstance(x,bool) and math.isfinite(x) else None

def window(obj,used_key,reset_key):
    if not isinstance(obj,dict):return None
    used=number(obj.get(used_key)); reset=number(obj.get(reset_key))
    if used is None or not 0<=used<=100:return None
    return {'used':used,'reset':int(reset) if reset and reset>0 else None}

def claude_snapshot(data,now=None):
    limits=data.get('rate_limits') or {}; result={}
    for src,dst in [('five_hour','session'),('seven_day','weekly')]:
        w=window(limits.get(src),'used_percentage','resets_at')
        if w:result[dst]=w
    if result:result['observed_at']=int(time.time() if now is None else now)
    return result

def codex_snapshot(data,now=None):
    bucket=(data.get('rateLimitsByLimitId') or {}).get('codex') or data.get('rateLimits') or {}
    result={}
    for key in ['primary','secondary']:
        obj=bucket.get(key) or {}; w=window(obj,'usedPercent','resetsAt'); duration=obj.get('windowDurationMins')
        if w and duration==300:result['session']=w
        elif w and duration==10080:result['weekly']=w
    if result:result['observed_at']=int(time.time() if now is None else now)
    return result or {'error':'No five-hour or seven-day Codex quota returned'}

def profile_id(value):
    if not re.fullmatch(r'[A-Za-z0-9_-]{1,40}',value):raise ValueError('Profile must be 1-40 letters, digits, underscores or hyphens')
    return value

def claude_auth_status(data,returncode):
    if not isinstance(data,dict):return 'unknown'
    method=data.get('authMethod')
    if returncode==0 and method=='claude.ai':return 'signed_in'
    if returncode==0 and method in ('oauth_token','api_key','api_key_helper','third_party'):return 'other_auth'
    if returncode==1 and method=='none':return 'signed_out'
    return 'unknown'

def check_claude_auth():
    exe=shutil.which('claude') or shutil.which('claude.cmd')
    if not exe:return 'unknown'
    cmd=[exe,'auth','status']
    if os.name=='nt' and exe.lower().endswith(('.cmd','.bat')):cmd=['cmd.exe','/d','/c',exe,'auth','status']
    try:
        p=subprocess.run(cmd,capture_output=True,text=True,encoding='utf-8',timeout=4)
        return claude_auth_status(json.loads(p.stdout),p.returncode)
    except Exception:return 'unknown'

def capture_claude(profile='default',check_auth=False):
    import sys
    try:
        d=claude_snapshot(json.load(sys.stdin))
        if check_auth:
            state=check_claude_auth()
            if state in ('signed_out','other_auth'):d={}
            d['auth_state']=state;d['auth_checked_at']=int(time.time())
        if d:
            HOME.mkdir(mode=0o700,parents=True,exist_ok=True)
            import tempfile
            with tempfile.NamedTemporaryFile(mode='w',dir=HOME,delete=False,encoding='utf-8') as f:json.dump(d,f); tmp=f.name
            os.replace(tmp,HOME/('claude-'+profile_id(profile)+'.json'))
        print('AI Pulse | Claude usage captured' if d else 'AI Pulse | waiting for rate limits')
    except Exception:print('AI Pulse | usage unavailable')

def safe_email(value):
    return value if isinstance(value,str) and len(value)<=254 and re.fullmatch(r'[^\s@]+@[^\s@]+\.[^\s@]+',value) else None

def account_identity(result):
    account=result.get('account')
    if not isinstance(account,dict):return {'auth_state':'signed_out'}
    if account.get('type')!='chatgpt':return {'auth_state':'other_auth'}
    safe={'auth_state':'signed_in'}
    email=safe_email(account.get('email'))
    if email:safe['email']=email
    plan=account.get('planType')
    if isinstance(plan,str) and re.fullmatch(r'[A-Za-z0-9_-]{1,40}',plan):safe['plan']=plan
    return safe

def device_details(result):
    url=result.get('verificationUrl');code=result.get('userCode');login_id=result.get('loginId')
    if not isinstance(url,str) or not isinstance(code,str) or not isinstance(login_id,str):raise ValueError('Invalid login response')
    # Do not open arbitrary links or forward credentials from RPC output.
    if url!='https://auth.openai.com/codex/device' or not re.fullmatch(r'[A-Z0-9-]{4,32}',code) or len(login_id)>128:raise ValueError('Unexpected device login response')
    return {'state':'pending','verification_url':url,'user_code':code},login_id

class CodexRPC:
    def __enter__(self):
        exe=shutil.which('codex') or shutil.which('codex.cmd')
        if not exe:raise RuntimeError('Codex CLI not found')
        cmd=[exe,'app-server']
        if os.name=='nt' and exe.lower().endswith(('.cmd','.bat')):cmd=['cmd.exe','/d','/c',exe,'app-server']
        self.p=subprocess.Popen(cmd,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,encoding='utf-8',errors='replace')
        self.q=queue.Queue();self.pending=[];self.serial=0
        def read():
            try:
                for line in self.p.stdout:
                    try:self.q.put(json.loads(line))
                    except ValueError:pass
            finally:self.q.put(None)
        threading.Thread(target=read,daemon=True).start()
        try:
            self.request('initialize',{'clientInfo':{'name':'ai_pulse','title':'AI Pulse','version':'4.0.0'}})
            self.send({'method':'initialized'});return self
        except Exception:self.__exit__(None,None,None);raise
    def __exit__(self,*args):
        self.p.terminate()
        try:self.p.wait(timeout=2)
        except subprocess.TimeoutExpired:self.p.kill();self.p.wait()
        self.p.stdin.close();self.p.stdout.close()
    def send(self,obj):self.p.stdin.write(json.dumps(obj)+'\n');self.p.stdin.flush()
    def next(self,timeout):
        msg=self.q.get(timeout=timeout)
        if msg is None:raise RuntimeError('Codex stopped')
        return msg if isinstance(msg,dict) else {}
    def request(self,method,params=None):
        self.serial+=1;ident=self.serial;obj={'id':ident,'method':method}
        if params is not None:obj['params']=params
        self.send(obj);end=time.monotonic()+8
        while time.monotonic()<end:
            msg=self.next(max(.01,end-time.monotonic()))
            if msg.get('id')==ident:
                if 'error' in msg:raise RuntimeError('Codex RPC failed')
                return msg.get('result') or {}
            if len(self.pending)<200:self.pending.append(msg)
        raise RuntimeError('Codex request timed out')
    def read_account(self):return account_identity(self.request('account/read',{'refreshToken':False}))
    def snapshot(self):
        identity=self.read_account()
        if identity['auth_state']!='signed_in':return {**identity,'error':'No ChatGPT subscription login detected'}
        try:limits=codex_snapshot(self.request('account/rateLimits/read'))
        except Exception:limits={'error':'Rate limits unavailable'}
        # Recheck identity so a concurrent account switch does not assign quotas to another user.
        if identity!=self.read_account():return {'auth_state':'unknown','error':'Account changed during refresh'}
        return {**identity,**limits}

def query_codex():
    with CodexRPC() as rpc:return rpc.snapshot()

class Login:
    def __init__(self,state,enabled=False):
        self.state=state;self.enabled=enabled;self.lock=threading.Lock();self.value={'state':'idle'};self.cancel=threading.Event();self.running=False
    def status(self):
        with self.lock:return dict(self.value) if self.enabled else {'state':'disabled'}
    def set(self,value):
        with self.lock:self.value=value
    def start(self):
        with self.lock:
            if not self.enabled:return {'state':'disabled'}
            if self.running:return dict(self.value)
            self.running=True;self.cancel.clear();self.value={'state':'starting'}
        threading.Thread(target=self.work,daemon=True).start();return self.status()
    def stop(self):
        self.cancel.set();return self.status()
    def work(self):
        try:
            with self.state.rpc_lock, CodexRPC() as rpc:
                if self.cancel.is_set():self.set({'state':'cancelled'});return
                identity=rpc.read_account()
                if identity['auth_state']=='signed_in':
                    with self.state.lock:self.state.codex=rpc.snapshot()
                    self.set({'state':'already_connected'});return
                if identity['auth_state']!='signed_out':self.set({'state':'other_auth'});return
                detail,login_id=device_details(rpc.request('account/login/start',{'type':'chatgptDeviceCode'}));self.set(detail)
                deadline=time.monotonic()+600
                while time.monotonic()<deadline and not self.cancel.is_set():
                    try:msg=rpc.pending.pop(0) if rpc.pending else rpc.next(1)
                    except queue.Empty:continue
                    params=msg.get('params') or {}
                    if msg.get('method')=='account/login/completed' and params.get('loginId')==login_id:
                        if params.get('success') is True:
                            snapshot=rpc.snapshot()
                            with self.state.lock:self.state.codex=snapshot
                            self.set({'state':'connected' if snapshot.get('auth_state')=='signed_in' else 'error'})
                        else:self.set({'state':'error'})
                        return
                try:rpc.request('account/login/cancel',{'loginId':login_id})
                except Exception:pass
                self.set({'state':'cancelled' if self.cancel.is_set() else 'expired'})
        except Exception:self.set({'state':'error'})
        finally:
            with self.lock:self.running=False

class State:
    def __init__(self):self.lock=threading.Lock();self.rpc_lock=threading.Lock();self.codex={};self.last=0
    def refresh(self):
        while True:
            try:
                with self.rpc_lock:d=query_codex()
            except Exception:d={'error':'Codex unavailable; verify CLI login and version'}
            with self.lock:
                if 'error' in d and 'auth_state' not in d:self.codex={**self.codex,**d,'auth_state':'unknown'}
                else:self.codex=d
            time.sleep(120)
    def payload(self):
        accounts=[]
        files=sorted(HOME.glob('claude-*.json'))
        if (HOME/'claude.json').is_file() and not (HOME/'claude-default.json').is_file():files.insert(0,HOME/'claude.json')
        for path in files[:59]:
            try:
                profile='default' if path.name=='claude.json' else profile_id(path.stem[7:])
                snapshot=json.loads(path.read_text(encoding='utf-8'));safe={}
                for k in ('session','weekly'):
                    w=window(snapshot.get(k),'used','reset')
                    if w:safe[k]=w
                if safe:safe['observed_at']=int(number(snapshot.get('observed_at')) or 0)
                else:safe['error']='Waiting for usage'
                auth=snapshot.get('auth_state');checked=number(snapshot.get('auth_checked_at'))
                if auth in ('signed_in','signed_out','other_auth','unknown') and checked:
                    safe['auth_state']=auth if -60<=time.time()-checked<=1800 else 'unknown'
                    safe['auth_checked_at']=int(checked)
                accounts.append({'provider':'claude','id':'claude-'+profile,'label':profile,**safe})
            except Exception:continue
        with self.lock:codex=dict(self.codex) or {'error':'Waiting for Codex'}
        email=codex.get('email'); identity_id='codex-'+hashlib.sha256(email.lower().encode()).hexdigest()[:24] if email else 'codex-default'
        accounts.append({'provider':'codex','id':identity_id,'label':'default',**codex})
        return {'schema':2,'accounts':accounts}

def serve(port,allow_login=False):
    HOME.mkdir(mode=0o700,parents=True,exist_ok=True); path=HOME/'pairing.key'
    if not path.exists():
        try:
            fd=os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
            with os.fdopen(fd,'w') as f:f.write(secrets.token_urlsafe(32))
        except FileExistsError:pass
    token=path.read_text().strip();state=State();login=Login(state,allow_login);threading.Thread(target=state.refresh,daemon=True).start()
    class Handler(BaseHTTPRequestHandler):
        def authorized(self):
            return hmac.compare_digest(self.headers.get('Authorization','').encode(),('Bearer '+token).encode())
        def reply(self,data):
            body=json.dumps(data).encode();self.send_response(200);self.send_header('Content-Type','application/json');self.send_header('Cache-Control','no-store');self.send_header('Content-Length',str(len(body)));self.end_headers();self.wfile.write(body)
        def do_GET(self):
            if not self.authorized():self.send_error(401);return
            if self.path=='/usage':self.reply(state.payload())
            elif self.path=='/codex/login':self.reply(login.status())
            else:self.send_error(404)
        def do_POST(self):
            if not self.authorized():self.send_error(401);return
            if self.headers.get('Content-Length','0')!='0' or self.headers.get('Transfer-Encoding'):self.send_error(400);return
            if self.path=='/codex/login/start':self.reply(login.start())
            elif self.path=='/codex/login/cancel':self.reply(login.stop())
            else:self.send_error(404)
        def log_message(self,*args):pass
    print('AI Pulse pairing key (keep private):',token,flush=True);print('Listening on loopback only. Expose privately using HTTPS, not Funnel.',flush=True)
    ThreadingHTTPServer(('127.0.0.1',port),Handler).serve_forever()

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('mode',choices=['serve','claude']);parser.add_argument('--port',type=int,default=8765);parser.add_argument('--allow-codex-login',action='store_true');parser.add_argument('--check-auth',action='store_true');parser.add_argument('--profile',default='default',type=profile_id);args=parser.parse_args()
    if args.mode=='claude':capture_claude(args.profile,args.check_auth)
    else:serve(args.port,args.allow_codex_login)
