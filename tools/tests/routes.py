import asyncio, json, re
from playwright.async_api import async_playwright
base=open('/home/claude/test/e2e.py').read()
exec(base[base.index('g=open('):base.index('\nSTUB=')])
ANS={}
STUB=eval(base[base.index('\nSTUB=')+6:base.index('\nasync def main')].strip())
note="""dumpy level|explain how dumpy level system level|Dumpy level surveying|how does a dumpy level work|auto level|types of levels|two peg test|change point|parallax|what is reduced level|bernoulli's equation|limit state method|limit state of collapse|cavitation|what is bod|BOD and COD|unit hydrograph|time factor|superelevation|webster method|cbr test|hydraulic jump|critical path method|eigenvalues|one way slab|doubly reinforced beam|development length|water hammer|duty and delta|lacey theory|activated sludge process|setting time of cement|stopping sight distance|rapid sand filter|specific energy|francis turbine|block shear|influence line|simpson's rule|creep|newton raphson method|liquid limit|plastic limit|moment area method|explain venturimeter|difference between flexible and rigid pavement|aquifer|phi index|darcy weisbach|froude number|marshall test|prestressed concrete|green shield model""".split('|')
ai="""why is a dumpy level called dumpy|how to use a dumpy level in the field|capital of france|how do volcanoes form|who invented concrete|give me 3 tips to focus|what is photosynthesis|tidal bore|geosynthetics|soil nailing|how many planets are there|write a short paragraph on dams|why do bridges need expansion joints|explain more""".split('|')
app="""which lecture is next|what is left today|what room is geotech|did i finish the transformer video|when is my surveying test|how much did i study this week|what should i do now|is my bee exam moved|how many lectures did i miss""".split('|')
chg="""i finished the transformer video|add triaxial test assignment due monday|mark surveying lecture as attended|limit instagram to 30 minutes|remind me at 7 pm to revise bearing capacity|change bee exam to 9 january|stop blocking|set study target to 90 minutes""".split('|')
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); q=await b.new_page(viewport={'width':390,'height':844})
    errs=[]; q.on('pageerror',lambda e:errs.append(str(e))); q.on('console',lambda m:errs.append(m.text) if m.type=='error' else None); await q.add_init_script(STUB)
    await q.goto('file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'); await q.wait_for_timeout(900)
    f="t=>{chat=[];const s=isDoubt(t)?'doubt':isGeneral(t)?'general':canChange(t)?'CHANGE':'app';const h=helpAnswer(t),y=syllabusAnswer(t),fa=canChange(t)?'':factAnswer(t),n=canChange(t)||NUMERICAL(t)?'':noteFor(t);return [s,h?'HELP':fa?'FACT':y?'SYL':n?'NOTE':'-',(h||fa||y||n).slice(0,90).replace(/\\n/g,' '),offlineRequest(t).tools.length]}"
    for nm,l in [('NOTE',note),('AI',ai),('APP',app),('CHG',chg)]:
      print('##',nm)
      for t in l:
        r=await q.evaluate(f,t); bad=(nm=='NOTE' and r[1]!='NOTE') or (nm=='AI' and (r[1]!='-' or r[0] not in('doubt','general'))) or (nm=='APP' and r[0] in('doubt','general','CHANGE') and r[1]=='-') or (nm=='CHG' and (r[0]!='CHANGE' or r[1]!='-'))
        print('X ' if bad else '  ',t,r)
    hits=await q.evaluate("()=>NOTES3.map(n=>[n[1].slice(0,40),nearNotes(n[2],3).includes(n[1])])"); print('near self-miss',sum(not h[1] for h in hits))
    print('ERR',errs); await b.close()
asyncio.run(main())
