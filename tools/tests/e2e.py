import asyncio, json, re
from playwright.async_api import async_playwright
raw=open('/home/claude/test/ci.txt').read()
ANS={}
for q,a in re.findall(r'^Q (.*?)  \[want.*?\]\n(?:W0000.*\n|line.*\n)*A (\[.*\])$',raw,re.M): ANS[q]=json.loads(a)
ANS["what is a mat foundation"]=[{"text":"A mat is a big slab.\n**Formula:** q = P/A\n* P: load\nKey words: slab, load, soil"}]
ANS["is my geotech file due this week"]=[{"text":"Yes, it is due on Monday, 28 Dec."}]
ANS["which room is free at lunch"]=[{"text":"Room C309 is free."}]
ANS["calculate max bending moment of simply supported beam 4 m with udl 10 kN/m"]=[{"text":"BAD 40"}]
ANS["find the efficiency of transformer 10 kVA at full load, iron loss 100 W, copper loss 200 W"]=[{"text":"BAD"}]
src=open('/home/claude/gate-tracker/tools/audit_ui.py').read(); AUDIT=re.search(r'AUDIT = """(.*?)"""',src,re.S).group(1).replace('\\\\','\\')
g=open('/home/claude/test/gen.py').read(); exec(g[g.index('ST='):g.index('async def main')])
STUB="""(()=>{const D=Date,T=new D(2026,11,24,11,5).getTime();class F extends D{constructor(...a){super(...(a.length?a:[T]))}static now(){return T}};window.Date=F;
window.ONLINE=false;window.LS='ready';window.CALEV=[];const ANS=%s;let st=localStorage.getItem('gt')||%s;
const base={load:()=>localStorage.getItem('gt')||st,save:j=>localStorage.setItem('gt',j),online:()=>window.ONLINE,localStatus:()=>JSON.stringify(Object.assign({state:'none',ram:11.6e9,canBig:true,smallSize:2588147712,bigSize:3659530240},{ready:{state:'ready',model:'small',size:2588147712,used:2588147712},big:{state:'ready',model:'big',size:3659530240,used:3659530240},upgrading:{state:'ready',model:'small',used:2588147712,dl:{model:'big',state:'downloading',size:3659530240,got:9e8}},paused:{dl:{model:'big',state:'paused',why:3,size:3659530240,got:9e8}},fell:{state:'ready',model:'small',used:2588147712,fell:true}}[window.LS]||{})),
localAsk:(id,r)=>{const q=JSON.parse(r).messages.pop().text;const a=ANS[q];window.LAST=q;setTimeout(()=>onGemini(id,a?200:-2,a?JSON.stringify({candidates:[{content:{parts:a}}]}):'no'),30)},
geminiStream:(id,k,m,b)=>{if(window.GSTUB)return window.GSTUB(id,k,m,b);window.GEM=(window.GEM||[]).concat(JSON.parse(b).contents.pop().parts[0].text);setTimeout(()=>onGemini(id,200,JSON.stringify({candidates:[{content:{parts:[{text:'Gemini says 20 kNm'}]}}]})),30)},
gemini:(id,k,m,b)=>{window.VREQ=(window.VREQ||[]).concat(b);setTimeout(()=>onGemini(id,VRES[0],VRES[1]),10)},notifyAnswer:(t,x)=>{window.NOTE=t+': '+x},calendarOk:()=>true,calendarEvents:()=>'[]',addDeadlineEvent:(t,d,b,e)=>{window.CALEV.push(t);return 'c'+window.CALEV.length},listApps:()=>JSON.stringify([{pkg:'com.instagram.android',label:'Instagram'}]),aiLimits:()=>'{}',takePomos:()=>'[]',timerState:()=>'{"running":false}',essentialApps:()=>'[]',lectureMinutes:()=>0,versionCode:()=>30,secret:()=>'x',screenTime:()=>'{"days":[],"labels":{}}',hasUsageAccess:()=>true,blockerOn:()=>true,notifOn:()=>true,dndOk:()=>true,ready:()=>''};
window.Android=new Proxy(base,{get:(o,k)=>k in o?o[k]:()=>''});})()"""%(json.dumps(ANS),json.dumps(json.dumps(ST)))
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); q=await b.new_page(viewport={'width':390,'height':844})
    q.on('pageerror',lambda e:print('ERR',e)); await q.add_init_script(STUB)
    await q.goto('file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'); await q.wait_for_timeout(900)
    print('CCE',await q.evaluate("S.deadlines.map(x=>x.what+' '+x.due)"),await q.evaluate("CALEV.length"))
    await q.evaluate("openAssist()")
    for t in ANS:
      r=await q.evaluate("async t=>{window.LAST='';const before=chat.length;await askAssistant(t);return chat.slice(before+1).map(m=>(m.exact?'[data] ':m.note?'[note] ':m.role=='note'?'[sys] ':'[ai] ')+m.text+(m.actions?' >> '+m.actions.join(' | '):'')).join(' // ')}",t)
      print('•',t,'\n   ',r.replace('\n',' ')[:420])
    print('AUDIT ask',await q.evaluate(AUDIT)); await q.screenshot(path='/home/claude/test/ask.png')
    print('queue',await q.evaluate("S.askQueue.map(x=>x.text)"))
    await q.evaluate("closeSheet();ONLINE=true;onBackOnline()"); await q.wait_for_timeout(3000)
    print('after online',await q.evaluate("[S.askQueue.length,window.GEM,window.NOTE]"))
    for st in ['ready','upgrading','big','fell','paused','none']:
      await q.evaluate("s=>{LS=s;openTab('settings')}",st); print(st,await q.evaluate(AUDIT)); 
      await q.evaluate("document.querySelector('#localBox').scrollIntoView({block:'center'})"); await q.screenshot(path=f'/home/claude/test/set_{st}.png')
    await q.evaluate("localSheet()"); await q.wait_for_timeout(700); await q.screenshot(path='/home/claude/test/sheet.png'); print('sheet',await q.evaluate(AUDIT))
    # no model at all, offline
    await q.evaluate("LS='none';ONLINE=false;chat=[];closeSheet();openAssist()"); print('nomodel',await q.evaluate("async()=>{await askAssistant('which lecture is next?');await askAssistant('why is concrete weak in tension');return chat.map(m=>m.text)}"))
    await b.close()
asyncio.run(main())
