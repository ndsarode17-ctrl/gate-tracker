# PDF notes: split by topic, join overlapping ones, checks, Ask shortcuts, calculator. usage: python3 notes.py [screenshot folder]
import asyncio, json, os, sys
from playwright.async_api import async_playwright
APP = 'file://' + os.path.abspath(os.path.join(os.path.dirname(__file__), '../../android/app/src/main/assets/index.html')); OUT = sys.argv[1] if len(sys.argv) > 1 else ''
def T(s, u, t, n, same='', pages=(1,), **k): return dict(dict(subject=s, subject_name='', unit=u, title=t, same_as=same, pages=list(pages), notes=n, keywords=['k'], quiz=[{'q':'Q?','a':'A'}], check=[]), **k)
READ1 = {'readable':True,'topics':[T('GEO',2,"Darcy's law","**Darcy's law**\n- Flow is proportional to hydraulic gradient\n- q = k·i·A",pages=(1,2)),T('SA',3,'Moment distribution method','- Stiffness K = 4EI/L when far end is fixed\n- Carry over factor 0.5',pages=(2,3)),T('OTHER',1,'Ecosystem','- Living and non-living parts',subject_name='Environmental Studies',pages=(4,))]}
READ2 = {'readable':True,'topics':[T('GEO',2,'Darcys law of permeability',"- v = k·i\n- Valid for laminar flow\n- i = h/L",same='@DARCY'),T('SA',3,'The Moment Distribution Method','- K = 3EI/L when far end is hinged\n- Carry over factor 0.6'),T('GEO',3,'Proctor test','- Finds OMC and MDD')]}
MERGE_D = {'notes':"**Darcy's law**\n- Flow is proportional to hydraulic gradient, for laminar flow\n- q = k·i·A\n- v = k·i",'keywords':['k'],'quiz':[],'check':[],'differences':[]}   # loses i = h/L on purpose
MERGE_BAD = {'notes':'- Stiffness 4EI/L\n- 99 is the magic number here','keywords':[],'quiz':[],'check':[],'differences':[]}
MERGE_M = {'notes':'- Stiffness K = 4EI/L when far end is fixed\n- K = 3EI/L when far end is hinged\n- Carry over factor 0.6 (check)','keywords':[],'quiz':[],'check':[],'differences':[{'point':'Carry over factor','versions':[{'source':'You','says':'0.5'},{'source':'Patil (sir)','says':'0.6'}]}]}
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox']); q = await b.new_page(viewport={'width':820,'height':1180}); errs = []; q.on('pageerror', lambda e: errs.append(str(e)))
        await q.add_init_script("""(()=>{const D=Date,T0=new D(2027,0,11,10,20).getTime();class F extends D{constructor(...a){super(...(a.length?a:[T0]))}static now(){return T0+(F.k=(F.k||0)+1)}};window.Date=F;
          window.ONLINE=false; window.REQ=[]; window.RES=[]; window.FILES={};
          const px='data:image/svg+xml;utf8,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="140" height="200"><rect width="140" height="200" fill="#eee"/></svg>'); window.PX=px;
          const base={load:()=>'',save(){},ready:()=>'',online:()=>window.ONLINE,versionCode:()=>1,photoBase64:()=>'QUJD',savePhoto:(n)=>px,deletePhoto(){window.DEL=(window.DEL||0)+1},pickPdf(){window.PICKED=1},localStatus:()=>'{"state":"none"}',
            gemini(id,key,model,req){REQ.push(JSON.parse(req)); let r=RES.shift(); if(!r) return setTimeout(()=>onGemini(id,429,'{}'),5); r=JSON.parse(JSON.stringify(r).replace('@DARCY',(S.noteTopics.find(t=>/Darcy/.test(t.title))||{}).id||'x')); setTimeout(()=>onGemini(id,200,JSON.stringify({candidates:[{content:{parts:[{text:JSON.stringify(r)}]}}]})),5)}};
          window.Android=new Proxy(base,{get:(o,k)=>k in o?o[k]:()=>''}); })()""")
        await q.goto(APP); await q.wait_for_timeout(700); ev = q.evaluate
        async def shot(n):
            if OUT: await q.wait_for_timeout(350); await q.screenshot(path=f'{OUT}/{n}.png')
        def ok(n, c, x=''): print('ok ' if c else 'BAD', n, '' if c else x)
        await ev("S.settings.geminiKey='k'; S.settings.beeExam='2027-01-07'; openTab('notes')"); await shot('n0')
        pages = "Array.from({length:%d},(_,i)=>({name:'%s_'+i+'.jpg',url:PX}))"
        await ev("onPdf({name:'mixed notes',pages:%s,total:8,cut:false})" % (pages % (8, 'a'))); await shot('n1')
        await ev("pnSave()"); r = await ev("[S.photoNotes.length,S.photoNotes.map(n=>n.photos.length),S.photoNotes[0].status,S.photos.length,(S.days[todayStr()]||{}).unlocked]"); ok('saved offline in 2 parts', r == [2,[6,2],'wait',8,'photos'], r)
        await ev("window.ONLINE=true; RES=%s" % json.dumps([READ1, {'readable':True,'topics':[T('GEO',2,"Darcy's Law",'- k depends on grain size')]}, MERGE_D | {'notes':MERGE_D['notes'].replace('\n- v = k·i','')}])); await ev("flushPhotoNotes()")
        r = await ev("S.noteTopics.map(t=>[t.subject,t.other||'',t.unit,t.title,t.parts.length,t.status])"); ok('3 topics, split topic joined', r == [['GEO','',2,"Darcy's law",2,'ok'],['SA','',3,'Moment distribution method',1,'ok'],['GATE','Environmental Studies',1,'Ecosystem',1,'ok']], r)
        ok('revision for own notes', await ev("S.topics.length") == 3); ok('page subjects', await ev("S.photos[2].subject") == 'SA')
        # sir's PDF, overlapping
        await ev("onPdf({name:'Patil sir notes',pages:%s,total:3,cut:false})" % (pages % (3, 'b'))); ok('sir guessed from file name', await ev("pn.src") == 'sir'); await ev("pn.who='Patil'; RES=%s; pnSave()" % json.dumps([READ2, MERGE_D, MERGE_BAD, MERGE_M])); await q.wait_for_timeout(600)
        r = await ev("S.noteTopics.map(t=>[t.title,t.parts.length,t.status])"); ok('overlaps joined, new one added', [x[1] for x in r] == [3,2,1,1], r)
        d = await ev("S.noteTopics[0].notes"); ok('lost formula put back with its source', 'i = h/L (Patil (sir))' in d, d)
        r = await ev("[S.noteTopics[1].notes,S.noteTopics[1].diff.length,REQ.length]"); ok('made-up number refused, asked again', '99' not in r[0] and r[1] == 1, r)
        ok('sir-only topic not in revision', await ev("S.topics.length") == 3)
        ok('prompt has known topics and source names', await ev("JSON.stringify(REQ).includes('Patil (sir)') && REQ.some(r=>r.contents[0].parts.some(p=>/Darcy's law/.test(p.text||'') && /same_as/.test(p.text||'')))"))
        await ev("closeSheet(); openTab('notes'); document.querySelectorAll('#v-notes details').forEach(d=>d.open=true)"); await shot('n2'); await ev("ntOpen(S.noteTopics[1].id)"); await shot('n3')
        # take out and join again
        await ev("ONLINE=false; ntSplit(S.noteTopics[1].id,1)"); ok('taken out', await ev("S.noteTopics[1].parts.length") == 1 and await ev("S.noteTopics.length") == 5)
        await ev("ntJoin(S.noteTopics[4].id,S.noteTopics[1].id)"); ok('joined by hand', await ev("[S.noteTopics.length,S.noteTopics[1].parts.length,S.noteTopics[1].status].join()") == '4,2,merge')
        # sync: phone adds a part, tablet adds another
        r = await ev("""(()=>{const B=[JSON.parse(JSON.stringify(S.noteTopics[2]))],L=JSON.parse(JSON.stringify(B)),R=JSON.parse(JSON.stringify(B)),pt=n=>Object.assign({},B[0].parts[0],{n}); L[0].parts.push(pt('x1'));ntSettle(L[0]);R[0].parts.push(pt('x2'));ntSettle(R[0]); const a=merge3(B,L,R,'noteTopics',1)[0],c=merge3(B,R,L,'noteTopics',1)[0]; return [a.parts.length,a.status,c.parts.length]})()"""); ok('two devices', r == [3,'merge',3], r)
        # delete sir's file
        await ev("(()=>{const d=S.photoNotes.find(n=>n.src==='sir').doc,b=document.createElement('button');b.textContent='Delete';pnDelete(d,b);pnDelete(d,b)})()"); r = await ev("[S.noteTopics.length,S.noteTopics.map(t=>t.parts.length).join(),S.photos.length]"); ok('file deleted everywhere', r == [3,'2,1,1',8], r)
        # friend's PDF does not unlock
        await ev("S.days[todayStr()].unlocked=''; onPdf({name:'x',pages:%s,total:1,cut:false}); pn.src='friend'; pn.who='Rahul'; pnSave()" % (pages % (1, 'c'))); ok('friend notes are not a check-in', not await ev("S.days[todayStr()].unlocked"))
        r = await ev("(onPdf({err:'This PDF has a password'}), S.photoNotes.length)"); ok('error handled', r == 3, r)
        # Ask
        print('--- ask'); await ev("closeSheet(); openAssist()")
        for x in ["wat lec do i have tmrw","and for b3?","what about wed","do i have class at 11 on monday","which lecture is at 11 tomorrow","busiest day","which days do i have surveying","how many practicals a week","who is in C208B on tuesday","my subjects","when is mentor","atendance","what is my timtable on thursdy","show my notes on darcy's law","which topics do i have notes on","integrate x^2 from 0 to 3","sin 30 + cos 60","a 4 pole 50 hz induction motor runs at 1440 rpm, find slip","solve x^2-5x+6=0","remind me at 7 pm to revise bearing capacity","explain darcy's law","how do i add a pdf","b1 on friday","is b3 free on friday","what is 15% of 640","bee exam","how many days till bee exam"]:
            n = await ev("chat.length"); await ev("t=>{ONLINE=true;RES=[];return Promise.race([askAssistant(t),new Promise(r=>setTimeout(r,900))])}", x); r = await ev("n=>chat.slice(n).filter(m=>m.role!=='user').map(m=>(m.src||(m.exact?'app':'')||(m.note?'note':'')||m.role)+' > '+m.text).join(' || ')", n); await ev("chatBusy=false; S.askQueue=[]"); print('Q', x, '\n    ', r[:330].replace('\n', ' | '))
        await shot('ask')
        # calculator
        await ev("calcSheet()"); 
        for k in ['sin','3','0',')','+','√','1','6',')','=']: await ev("k=>calKey(k)", k)
        ok('calculator', await ev("$('#cOut').textContent") == '= 4.5', await ev("$('#cOut').textContent")); await ev("calKey('S⇔D')"); ok('fraction', await ev("$('#cOut').textContent") == '= 9/2'); await ev("calKey('×');calKey('2')"); ok('goes on from Ans', await ev("cal.s") == 'Ans×2', await ev("cal.s")); await ev("calKey('⌫');calKey('⌫');calKey('⌫')"); ok('backspace', await ev("$('#cIn').value") == '', await ev("$('#cIn').value"))
        await ev("calKey('INV')"); await shot('calc'); await ev("calcTab(1); $('#cxIn').value='x^3 - 6x^2 + 11x - 6 = 0'; cxGo()"); await shot('calc2'); await q.set_viewport_size({'width':390,'height':844}); await ev("cal.inv=false;calcTab(0)"); await shot('calcphone'); await ev("closeSheet();openTab('today')"); await shot('today'); await ev("openTab('learn')"); await shot('learn')
        print('ERRORS', errs); await b.close()
asyncio.run(main())
