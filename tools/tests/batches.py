# timetable from 2 Jan 2027, old days unchanged, B1/B3 answers. usage: python3 batches.py [screenshot.png]
import asyncio, sys, os
from playwright.async_api import async_playwright
APP = 'file://' + os.path.abspath(os.path.join(os.path.dirname(__file__), '../../android/app/src/main/assets/index.html'))
QS = ["what do i have tomorrow","what does b1 have tomorrow","b1 practical on monday","b3 lectures on friday","where is b3 on thursday","which room is b1 on wednesday",
 "what practicals does batch 3 have","b1 timetable","B2 timetable for tuesday","b1 and b3 practical on tuesday","all batches practical on friday","when is b3 gte practical",
 "what does b1 have now","next lecture for b3","which lab does b1 have on thursday","b1 attendance","what is my attendance","when is my french class","which room is german",
 "foreign language room","who teaches ai","when is mentor","b3 schedule on monday","is b1 free on friday","b1 lectures yesterday","which lecture is at 11 tomorrow","batch 1 timetable on monday","how many lectures do i have on thursday","batches 1 and 3 practicals on wednesday"]
async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox'])
        pg = await b.new_page(viewport={'width':400,'height':1500}); errs=[]; pg.on('pageerror', lambda e: errs.append(str(e)))
        await pg.add_init_script("(()=>{const D=Date,T=new D(2027,0,2,10,20).getTime();class F extends D{constructor(...a){super(...(a.length?a:[T]))}static now(){return T}};window.Date=F;})()")
        await pg.goto(APP); await pg.wait_for_timeout(800)
        for d in ['2026-12-24','2026-12-25','2026-12-26','2026-12-27','2027-01-01','2027-01-02','2027-01-03','2027-01-04','2027-01-05','2027-01-06','2027-01-07','2027-01-08']:
            print(d, await pg.evaluate("d=>DAYNAMES[parse(d).getDay()]+': '+lecturesOn(d).map(x=>x.s+' '+x.code+(x.prac?' P':'')+' '+x.room).join(', ')", d))
        for q in QS: print('\nQ', q, '\n ', (await pg.evaluate("q=>factAnswer(q)", q)) or '-> AI')
        print('\nEDIT', await pg.evaluate("[runTool('set_lecture',{day:'Saturday',start:'13:00',end:'15:00',code:'FL',name:'French',room:'B-999'}), lecturesOn('2027-01-02').pop().room, lecturesOn('2026-12-26').length]"))
        print(await pg.evaluate("batchFacts()")); print('CTX', await pg.evaluate("assistContext().includes('B1: Monday') && offlineFacts(false).includes('B3: Monday')"))
        print('ROUTE', await pg.evaluate("['b1 timetable','what does b3 have on monday'].map(q=>[isQuestion(q),dayTalk(q),isGeneral(q),canChange(q)])"))
        if len(sys.argv) > 1:
            await pg.evaluate("delete S.settings.collegeTT2; render()"); await pg.screenshot(path=sys.argv[1])
        print('ERRORS', errs); await b.close()
asyncio.run(main())
