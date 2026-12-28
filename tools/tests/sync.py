import asyncio, json, base64, hashlib, random
from playwright.async_api import async_playwright
import sys
SEED=int(sys.argv[1]) if len(sys.argv)>1 else 5
SRC=open('/home/claude/test/big.py').read()
base=open('/home/claude/test/e2e.py').read()
exec(base[base.index('g=open('):base.index('\nSTUB=')]); ANS={}
STUB=eval(base[base.index('\nSTUB=')+6:base.index('\nasync def main')].strip())
STUB=STUB.replace("calendarOk:()=>true","photoBase64:u=>(window.FILES||{})[u]||'',savePhoto:(n,b)=>{window.FILES=window.FILES||{};FILES['file:///p/'+n]=b;return 'file:///p/'+n},deletePhoto:u=>{delete (window.FILES||{})[u];window.DELP=(window.DELP||0)+1},deleteEvent:id=>{window.DELE=(window.DELE||[]).concat(id)},deviceName:()=>window.NAME||'dev',calendarOk:()=>window.CALOK!==false")
class GH:
  def __init__(s): s.f={}; s.private=True; s.puts=0; s.fail=None
  async def h(s,route):
    r=route.request; u=r.url.split('/gate-tracker-data')[1]; 
    async def j(c,o): await route.fulfill(status=c,content_type='application/json',headers={'Access-Control-Allow-Origin':'*','Access-Control-Allow-Headers':'*','Access-Control-Allow-Methods':'*'},body=json.dumps(o))
    if r.method=='OPTIONS': return await j(200,{})
    if r.headers.get('authorization')!='Bearer github_pat_'+'a'*30: return await j(401,{})
    if s.fail: return await j(s.fail,{})
    if u=='': return await j(200,{'private':s.private})
    if u.startswith('/git/blobs/'):
      for c in s.f.values():
        if hashlib.sha1(c).hexdigest()==u[11:]: return await j(200,{'content':base64.b64encode(c).decode()})
    p=u[len('/contents/'):]; c=s.f.get(p); sha=hashlib.sha1(c).hexdigest() if c is not None else None
    if r.method=='GET': return await j(200,{'sha':sha,'content':base64.encodebytes(c).decode() if len(c)<1000000 else ''}) if c is not None else await j(404,{})
    b=json.loads(r.post_data)
    if r.method=='PUT':
      if c is not None and b.get('sha')!=sha: return await j(409 if b.get('sha') else 422,{})
      s.f[p]=base64.b64decode(b['content']); s.puts+=1; return await j(200 if c else 201,{})
    if r.method=='DELETE': del s.f[p]; return await j(200,{})
U='file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'
CORE="JSON.stringify((()=>{const o=syncOut();return stable(o)})())"
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); gh=GH(); errs=[]
    async def dev(name,extra='',w=390,h=844):
      c=await b.new_context(viewport={'width':w,'height':h}); q=await c.new_page(); q.on('pageerror',lambda e:errs.append(name+': '+str(e)))
      await q.route('https://api.github.com/**',gh.h); await q.add_init_script(STUB+f";window.NAME='{name}';window.ONLINE=true;"+extra); await q.goto(U); await q.wait_for_timeout(700); return q
    A=await dev('phone'); 
    await A.evaluate("()=>{S.settings.geminiKey='AIzaSECRET123';S.days['2026-12-23'].focusMin=50;S.photos.push({id:'p1',date:'2026-12-23',subject:'BEE',url:Android.savePhoto('2026-12-23_BEE_x_0.jpg','QUJD'),topics:[]});S.settings.limits={'com.instagram.android':30};toggleBee('u4.v')}")
    ev=await A.evaluate("CALEV.length"); K='github_pat_'+'a'*30
    await A.evaluate("k=>{S.settings.syncKey=k}",K); print('first sync',await A.evaluate("syncNow()"),await A.evaluate("syncErr"),list(gh.f))
    raw=gh.f['state.json'].decode(); print('leaks: gemini',('AIzaSECRET123' in raw),'syncKey',(K in raw),'limits',('instagram' in raw),'cal ids',('"cal"' in raw),'file urls',('file:///' in raw))
    T=await dev('tablet',"try{localStorage.setItem('gt',localStorage.getItem('gt')||'{}')}catch(e){};window.CALOK=false;",820,1180)
    print('tablet before',await T.evaluate("[S.deadlines.length,Object.keys(S.bee).length,locked()]"))
    await T.evaluate("k=>{S.settings.syncKey=k}",K); print('tablet sync',await T.evaluate("syncNow()"),await T.evaluate("[S.deadlines.map(x=>x.what),S.bee,S.settings.geminiKey,S.days['2026-12-23'].focusMin,S.photos.map(p=>p.url),S.settings.limits,locked(),(S.days['2026-12-24']||{}).unlocked]"))
    print('phone resync',await A.evaluate("syncNow()"),await A.evaluate("[S.deadlines.length,S.deadlines.filter(x=>x.cal).length,window.DELE||0]"),'same',await A.evaluate(CORE)==await T.evaluate(CORE))
    # minutes add up, untick and delete carry over
    await A.evaluate("()=>{S.days['2026-12-24'].focusMin=(S.days['2026-12-24'].focusMin||0)+25;toggleBee('u4.v')}"); await T.evaluate("()=>{day('2026-12-24').focusMin=(day('2026-12-24').focusMin||0)+50;deleteDeadline(S.deadlines.find(x=>x.what.includes('CCE 3')).id,true)}")
    for d in (A,T,A): await d.evaluate("syncNow()")
    print('add/untick/delete',await A.evaluate("[S.days['2026-12-24'].focusMin,S.bee,S.deadlines.length,window.DELE]"),await T.evaluate("[S.days['2026-12-24'].focusMin,S.bee,S.deadlines.length]"))
    # photo deleted on tablet goes everywhere
    await T.evaluate("()=>{S.photos=[];save(true)}"); 
    for d in (T,A,T): await d.evaluate("syncNow()")
    print('photo delete',await A.evaluate("[S.photos.length,Object.keys(FILES).length]"),[k for k in gh.f])
    # restart keeps base
    print('pre',await A.evaluate("[S.days['2026-12-24'],JSON.parse(localStorage.gt).days['2026-12-24'],localStorage.gt.length]"))
    await A.reload(); await A.wait_for_timeout(500); print('post',await A.evaluate("[S.days['2026-12-24'],localStorage.gt.length,!!S.sync,!!S.settings.syncKey]")); await A.evaluate("syncNow()"); print('restart',await A.evaluate("S.days['2026-12-24'].focusMin"))
    # random torture
    random.seed(SEED); add=0; start=await A.evaluate("S.days['2026-12-24'].focusMin")
    OPS=["toggleBee(BEE_UNITS[%d%%4].steps[%d%%3].length?BEE_UNITS[%d%%4].id+'.'+BEE_UNITS[%d%%4].steps[%d%%3][0]:'')","F","S.deadlines.push({id:uid(),what:'t%d',subject:'SA',due:'2027-01-%02d',type:'due',done:false});save()","if(S.deadlines.length)S.deadlines[%d%%S.deadlines.length].done=true;save()","if(S.deadlines.length>3)deleteDeadline(S.deadlines[%d%%S.deadlines.length].id,true)","setAtt('2026-12-%02d','10:00',['y','n','c',''][%d%%4])","set().targetMin=[30,60,90][%d%%3];save()","addTopics('SA',['topic%d'],'2026-12-24','');save()","if(S.topics.length)rate(S.topics[%d%%S.topics.length].id,'ok')"]
    for n in range(160):
      d=random.choice((A,T)); k=random.randrange(len(OPS)); x=random.randrange(100); op=OPS[k]
      if op=='F': add+=5; await d.evaluate("()=>{const x=day('2026-12-24');x.focusMin=(x.focusMin||0)+5;save()}")
      else:
        c=op.count('%d'); 
        if '%02d' in op: op=op%((x,x%27+1) if 't%d' in op else (x%8+17,x))
        else: op=op%tuple([x]*c)
        try: await d.evaluate("()=>{"+op+"}")
        except Exception as e: errs.append(str(e)[:120])
      if random.random()<.3: await d.evaluate("syncNow()")
      if random.random()<.08: await asyncio.gather(A.evaluate("syncNow()"),T.evaluate("syncNow()"))
      if random.random()<.05: gh.fail=500; await d.evaluate("syncNow()"); gh.fail=None
    for d in (A,T,A,T): await d.evaluate("syncNow()")
    a,t=await A.evaluate(CORE),await T.evaluate(CORE); print('random: same',a==t,'minutes',await A.evaluate("S.days['2026-12-24'].focusMin"),'expected',start+add,'topics dup',await A.evaluate("S.topics.length-new Set(S.topics.map(t=>t.id)).size"))
    p0=gh.puts; await A.evaluate("syncNow()"); await T.evaluate("syncNow()"); print('idle writes',gh.puts-p0)
    # undo after a sync doesn't lose sync base
    # wrong key, public repo
    await A.evaluate("()=>{S.settings.syncKey='github_pat_bad'}"); await A.evaluate("syncNow()"); print(await A.evaluate("syncErr"))
    gh2=GH(); gh2.private=False; X=await dev('x'); await X.unroute('https://api.github.com/**'); await X.route('https://api.github.com/**',gh2.h); await X.evaluate("k=>{S.settings.syncKey=k}",K); await X.evaluate("syncNow()"); print(await X.evaluate("syncErr"),gh2.puts)
    print('ERR',errs[:5])
    src=open('/home/claude/gate-tracker/tools/audit_ui.py').read(); import re; AUD=re.search(r'AUDIT = """(.*?)"""',src,re.S).group(1).replace('\\\\','\\')
    for tab in ['today','learn','notes','quiz','focus','settings']:
      await T.evaluate("t=>openTab(t)",tab); print('tablet',tab,await T.evaluate(AUD)); await T.screenshot(path=f'/home/claude/test/tab_{tab}.png')
    await b.close()
asyncio.run(main())
