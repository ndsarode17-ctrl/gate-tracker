import asyncio, json, re, sys
from playwright.async_api import async_playwright
base=open('/home/claude/test/e2e.py').read()
exec(base[base.index('g=open('):base.index('\nSTUB=')]) 
ANS={}
STUB=eval(base[base.index('\nSTUB=')+6:base.index('\nasync def main')].strip())
STUB=STUB.replace("aiLimits:()=>'{}'","aiLimits:()=>JSON.stringify(window.AIL||{}),aiForget:p=>{if(window.AIL)delete window.AIL[p]},aiRestore:j=>{window.AIL=JSON.parse(j)}")
topics=[t for t in open('/home/claude/test/topics.txt').read().replace('\n','|').split('|') if t]
app=[l for l in open('/home/claude/test/app.txt').read().split('\n') if l]
syl=["syllabus of geotech","what is my syllabus","what is in unit 3 of surveying","unit 4 of geotech topics","topics in unit 2 of structural analysis","explain unit 5 of surveying","surveying syllabus unit 1","what is the ai syllabus","cyber security syllabus","what is in unit 1 of cyber security","bee syllabus","bee unit 4 topics","m3 syllabus","maths 3 unit 5","mechanics of structures unit 3 syllabus","mos syllabus","is consolidation in my syllabus","is triaxial test in my syllabus","is moment distribution in my syllabus","is castigliano in my syllabus","is prestressed concrete in my syllabus","does my syllabus include photogrammetry","is slope stability in the syllabus","how many units in geotech","how many units are there in surveying","business economics syllabus","what are the topics in second unit of geotech","which topics are in unit 5 of structural analysis"]
ques=["how are the limits changed","can i change the instagram limit","what if i miss a lecture","is my bee exam moved","when should i start revision","why is instagram blocked","did you add my geotech assignment","how do i mark attendance for yesterday","should i block youtube","do i need to add the cce dates","what happens if i cancel a lecture","who can delete my data","is the reminder set for 7 pm","have i finished the transformer video","which lectures are marked missed","are the limits updated every monday","will the limit change tomorrow","what does set limit do","explain how to move a deadline","how to turn off blocking?","instagram limit?","was the bee exam date changed","can i undo a change","what did you change","does the app stop blocking on sunday"]
cmds=["limit instagram to 30 minutes","can you limit instagram to 30 min","please set instagram limit to 1 hour","remove the instagram limit","add geotech assignment due monday","could you remind me at 7 pm to call home","mark all lectures today as attended","tomorrow is a holiday","bee exam moved to 9 january","i finished the transformer video","turn on bedtime lock from 10:30 pm","i want to change my study target to 90 minutes","ok add a cce for surveying on 20 january","is tomorrow a holiday? if yes, mark it","block apps from 6 pm","set limit"]
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); q=await b.new_page(viewport={'width':390,'height':844})
    errs=[]; q.on('pageerror',lambda e:errs.append(str(e))); await q.add_init_script(STUB)
    await q.goto('file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'); await q.wait_for_timeout(900)
    ask="async t=>{const n=chat.length;chat=[];await askAssistant(t);const m=chat.filter(m=>m.role!=='user').pop();return m?[(m.exact?'data':m.src?(m.src.startsWith('How')?'help':'syl'):m.note?'note':m.role==='note'?'sys':'ai'),m.text,m.actions||[]]:['none','',[]]}"
    res={}
    async def run(name,qs):
      out=[]
      for t in qs: r=await q.evaluate(ask,t); out.append((t,r))
      res[name]=out; c={}
      for _,r in out: c[r[0]]=c.get(r[0],0)+1
      print(name,len(qs),c)
    await q.evaluate("openAssist()")
    await run('what is',["what is "+t for t in topics]); await run('explain',["explain "+t for t in topics]); await run('define',["define "+t+" in simple words" for t in topics])
    await run('app',app); await run('syl',syl)
    for n in ['what is','explain','define']: print(n,'-> not a note:',[t for t,r in res[n] if r[0]!='note'])
    print('APP not help/data:',[(t,r[0]) for t,r in res['app'] if r[0] not in('help','data')])
    print('SYL'); [print('  ',t,'=>',r[0],r[1].replace('\n',' ')[:150]) for t,r in res['syl']]
    json.dump(res,open('/home/claude/test/big.json','w'),ensure_ascii=False,indent=0)
    # rogue Gemini: always tries to change something
    await q.evaluate("""()=>{ONLINE=true;window.TOOLS_SENT=0;Android.geminiStream;}""")
    rogue="""(t)=>new Promise(async res=>{const g=(id,k,m,b)=>{const r=JSON.parse(b);window.SENT=!!(r.tools&&r.tools[0].functionDeclarations);setTimeout(()=>onGemini(id,200,JSON.stringify({candidates:[{content:{parts:[{functionCall:window.ROGUE}]}}]})),5)};window.GSTUB=g;chat=[];const before=JSON.stringify([S.settings.limits||{},S.deadlines,S.reminders||[],S.settings.beeExam,S.days]);await askAssistant(t);const m=chat.filter(m=>m.role!=='user').pop()||{};res([JSON.stringify([S.settings.limits||{},S.deadlines,S.reminders||[],S.settings.beeExam,S.days])!==before,(m.actions||[]).join('|')||m.text,window.SENT])})"""
    await q.evaluate("()=>{const o=window.Android;window.Android2=o}")
    bad=0
    for rg in [{"name":"set_app_limit","args":{"app":"Instagram","minutes":60}},{"name":"add_reminder","args":{"text":"x","time":"19:00","repeat":"daily"}},{"name":"update_deadline","args":{"match":"geotech","action":"delete"}},{"name":"set_date","args":{"field":"beeExam","date":"2027-01-20"}}]:
      await q.evaluate("r=>{window.ROGUE=r}",rg)
      for t in ques+app[:40]+["what is "+x for x in topics[:20]]:
        r=await q.evaluate(rogue,t)
        if r[0] or r[2]: bad+=1; print('  CHANGED/tools sent:',t,r)
    print('rogue Gemini on questions: bad =',bad)
    await q.evaluate("r=>{window.ROGUE=r}",{"name":"set_app_limit","args":{"app":"Instagram","minutes":60}})
    for t in cmds: r=await q.evaluate(rogue,t); print('  cmd',t,'=>',r)
    # undo brings back the app's own limit
    print('undo',await q.evaluate("""async()=>{window.AIL={'com.instagram.android':{min:45,goal:30}};aiAt=0;S.settings.limits={};window.ROGUE={name:'set_app_limit',args:{app:'Instagram',minutes:30}};chat=[];await askAssistant('limit instagram to 30 minutes');const mid=[JSON.stringify(effLimits()),JSON.stringify(AIL)];undoAssist();return [mid,JSON.stringify(effLimits()),JSON.stringify(AIL)]}"""))
    print('ERR',errs); await b.close()
asyncio.run(main())
