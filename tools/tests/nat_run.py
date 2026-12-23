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
    bad=0
    for l in open('/home/claude/test/nat.txt').read().strip().split('\n'):
      t,w=l.split('|'); r=await q.evaluate(ask,t); isn=r[0]=='note'; ok=(w=='' and not isn) or (w!='' and isn and r[1].startswith(w[2:]))
      if not ok: bad+=1; print('X',t,'| want',w or 'AI','| got',r[0],r[1].replace('\n',' ')[:110])
    print('natural questions wrong:',bad); print('ERR',errs); await b.close()
asyncio.run(main())
