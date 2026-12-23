import asyncio, json
from playwright.async_api import async_playwright
Q=[["which lecture is next?",""],["what room is my GTE lecture today?","C201"],["when is my next surveying CCE?","14 Jan"],["do i have any practical tomorrow","Geotech"],["what is left today?",""],["how many days till bee exam","14"],["what do i have on monday","Structural"],["who teaches structural analysis","Bhirud"],["what's my attendance","50"],
["add geotech assignment due monday 10 am","add_deadline"],["remind me at 7 pm today to submit the journal","add_reminder"],["i missed the surveying lecture today","mark_attendance"],["mark all lectures today as attended","mark_attendance"],["tomorrow is a holiday","set_no_college"],["bee exam moved to 9 january","set_date"],["i finished the transformer video","mark_bee_step"],["limit instagram to 30 minutes","set_app_limit"],["turn on bedtime lock from 10:30 pm","set_setting"],["add a CCE for structural analysis on 20 january on unit 1","add_test"],["remind me every weekday at 6:30 am to go to the gym","add_reminder"],["move the geotech file submission to 2 january","update_deadline"],
["why does a transformer not work on dc?",""],["what is the difference between plane surveying and geodetic surveying",""],["remind me every monday and friday at 8 pm to revise bee","add_reminder"],["submit the surveying journal on 5 jan, add it","add_deadline"],["set study target to 90 minutes","set_setting"],["turn off reminders","set_setting"],["i attended the 1:45 lecture today","mark_attendance"],["add math assignment","none"],["explain faraday's law",""],["what is slip in induction motor",""],["what is quick sand condition",""],["explain moment distribution method",""],["what is theodolite used for",""],["is my geotech file due this week","28"],["what should i study tonight","Transformer"],["calculate max bending moment of simply supported beam 4 m with udl 10 kN/m","20"]]
ST={"settings":{"geminiKey":"x"},"deadlines":[{"id":"z","what":"Geotech file submission","subject":"GEO","due":"2026-12-28","done":False,"type":"due"}],"days":{"2026-12-24":{"att":{}},"2026-12-23":{"att":{"10:00":"y","11:00":"n"}}}}
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); q=await b.new_page(viewport={'width':390,'height':844})
    q.on('pageerror',lambda e:print('ERR',e))
    await q.add_init_script("(()=>{const D=Date,T=new D(2026,11,24,11,5).getTime();class F extends D{constructor(...a){super(...(a.length?a:[T]))}static now(){return T}};window.Date=F;})()")
    u='file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'
    await q.goto(u); await q.evaluate("j=>{save=()=>{};S=Object.assign(S,j,{settings:Object.assign({},DEFAULTS,j.settings)});S.cceSur=false;S.bee=null;localStorage.setItem('gt',JSON.stringify(S))}",ST)
    await q.reload(); await q.wait_for_timeout(800)
    out=await q.evaluate("Q=>Q.map(([t,e])=>{chat=[];return {q:t,want:e,req:offlineRequest(t)}})",Q)
    json.dump(out,open('/home/claude/gate-tracker/aitest/requests.json','w'),ensure_ascii=False,indent=1)
    for o in out: print(len(json.dumps(o['req'])),len(o['req']['tools']),o['q'])
    print(out[0]['req']['system']); print(out[21]['req']['system'])
    await b.close()
asyncio.run(main())
