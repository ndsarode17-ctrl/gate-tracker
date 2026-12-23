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
STUB="""(()=>{const D=Date,T=new D(2026,11,23,21,43).getTime();class F extends D{constructor(...a){super(...(a.length?a:[T]))}static now(){return T}};window.Date=F;
window.ONLINE=false;window.LS='ready';window.CALEV=[];const ANS=%s;let st=localStorage.getItem('gt')||%s;
const base={load:()=>localStorage.getItem('gt')||st,save:j=>localStorage.setItem('gt',j),online:()=>window.ONLINE,localStatus:()=>JSON.stringify({state:window.LS,size:2588147712,got:900000000,ram:12e9,why:3}),
localAsk:(id,r)=>{const q=JSON.parse(r).messages.pop().text;const a=ANS[q];window.LAST=q;setTimeout(()=>onGemini(id,a?200:-2,a?JSON.stringify({candidates:[{content:{parts:a}}]}):'no'),30)},
geminiStream:(id,k,m,b)=>{window.GEM=(window.GEM||[]).concat(JSON.parse(b).contents.pop().parts[0].text);setTimeout(()=>onGemini(id,200,JSON.stringify({candidates:[{content:{parts:[{text:'Gemini says 20 kNm'}]}}]})),30)},
notifyAnswer:(t,x)=>{window.NOTE=t+': '+x},calendarOk:()=>true,calendarEvents:()=>'[]',addDeadlineEvent:(t,d,b,e)=>{window.CALEV.push(t);return 'c'+window.CALEV.length},listApps:()=>JSON.stringify([{pkg:'com.instagram.android',label:'Instagram'}]),aiLimits:()=>'{}',takePomos:()=>'[]',timerState:()=>'{"running":false}',essentialApps:()=>'[]',lectureMinutes:()=>0,versionCode:()=>30,secret:()=>'x',screenTime:()=>'{"days":[],"labels":{}}',hasUsageAccess:()=>true,blockerOn:()=>true,notifOn:()=>true,dndOk:()=>true,ready:()=>''};
window.Android=new Proxy(base,{get:(o,k)=>k in o?o[k]:()=>''});})()"""%(json.dumps(ANS),json.dumps(json.dumps(ST)))
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); q=await b.new_page(viewport={'width':390,'height':844})
    q.on('pageerror',lambda e:print('ERR',e)); await q.add_init_script(STUB)
    await q.goto('file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'); await q.wait_for_timeout(900)
    await q.evaluate("""()=>{S.days={};const d=n=>S.days[n]={att:{}};d('2026-12-21').att={'10:00':'y','11:00':'y','12:45':'y','15:00':'n'};d('2026-12-22').att={'11:00':'n','12:45':'n','13:45':'n','15:00':'n'};d('2026-12-23').att={'10:00':'n','11:00':'c','12:45':'c','15:00':'c'}}""")
    for t in ["what's my attendance count? how much time till i get 90%", 'how much time till i get 90% attendance of daily lectures', 'whats my attendance', 'what is my attendance and why is it low', 'is my attendance enough to sit in exam', 'how many lectures did i miss this week', 'how many lectures did i attend yesterday', 'can i bunk tomorrow', 'can i bunk tomorrow and stay above 75% attendance', 'if i miss tomorrow what will my attendance be', "if i miss friday's lectures and attend saturday what is my attendance", 'how many classes can i miss and keep 80% attendance', 'which lecture is next', 'which lecture is next and what topic will be taught', 'who takes geotech', "what is geotech teacher's phone number", 'is sir coming for surveying today', 'which practical do i have on friday', 'how many lectures tomorrow', 'how many lectures do i have this week', 'when does college end tomorrow', 'when does college start on saturday', 'which day has the least lectures', 'when is my next cce', 'when is my second cce', 'when is cce 3', 'how many cce are left', 'what is the syllabus for next cce', 'what time is the bee exam', 'where is the bee exam', 'how many marks is bee exam', 'how many days till bee exam and how many units left', 'when is bee exam', 'when are end sem exams', 'which exam is first', 'is there a holiday on 25 december', 'do i have college on sunday', "what's left today", 'what is left in bee', 'is there a break after surveying', 'when is lunch', 'which room is geotech in on friday', 'do i have free time tomorrow', 'what do i have after lunch today', 'what is next after this lecture', 'next practical', 'next surveying lecture', 'lectures on monday', 'lecture at 11 am on monday', 'how many surveying lectures did i miss this week', 'which exam is next', 'first lecture tomorrow', 'last lecture on friday', 'do i have a free lecture on tuesday', 'free time on saturday', 'who is my teacher for next lecture', 'can i bunk on friday', 'all exam dates', 'how many practicals this week', 'did i attend geotech today','do i have to go to college tomorrow','what do i have today','which class do i have now','is there surveying tomorrow']:
      print('•',t,'=>',await q.evaluate("t=>{const f=factAnswer(t);return f?f.split(String.fromCharCode(10)).join(' '):(!isDoubt(t)&&!CHANGES.test(t)&&/\\b(how (many|much|long|often)|least|most|lowest|highest|total|count|enough)\\b/i.test(t)?'--> refuses':'--> AI')}",t))
    await b.close()
asyncio.run(main())
