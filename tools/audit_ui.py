import asyncio, sys
from playwright.async_api import async_playwright
P='file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'

AUDIT = """(() => {
  const W = innerWidth, out = [];
  const vis = e => { const r = e.getBoundingClientRect(); const cs = getComputedStyle(e); return r.width > 0 && r.height > 0 && cs.visibility !== 'hidden' && cs.display !== 'none' && cs.opacity !== '0'; };
  const root = document.querySelector('#sheet.show') ? document.querySelector('#sheetBody') : document.querySelector('.full.show') || document.querySelector('main');
  const name = e => (e.id ? '#' + e.id : '') + (e.className && typeof e.className === 'string' ? '.' + e.className.trim().split(/\\s+/).join('.') : '') + ' "' + (e.innerText || e.value || '').trim().slice(0, 40).replace(/\\n/g, ' ') + '"';
  if (document.documentElement.scrollWidth > W + 1) out.push('PAGE wider than screen: ' + document.documentElement.scrollWidth);
  for (const e of root.querySelectorAll('*')) {
    if (!vis(e)) continue;
    const r = e.getBoundingClientRect(), cs = getComputedStyle(e);
    if (r.right > W + 1 || r.left < -1) out.push('OFF-SCREEN x ' + Math.round(r.left) + '..' + Math.round(r.right) + ' ' + name(e));
    if (e.tagName === 'svg' || e.closest('svg')) continue;
    const clipY = /hidden|clip/.test(cs.overflowY) && e.scrollHeight > e.clientHeight + 3;
    const clipX = /hidden|clip/.test(cs.overflowX) && e.scrollWidth > e.clientWidth + 3 && cs.textOverflow !== 'ellipsis';
    if (clipY && !e.classList.contains('bar')) out.push('CUT OFF vertically ' + e.scrollHeight + '>' + e.clientHeight + ' ' + name(e));
    if (clipX) out.push('CUT OFF horizontally ' + e.scrollWidth + '>' + e.clientWidth + ' ' + name(e));
    if (cs.overflowX === 'visible' && e.scrollWidth > e.clientWidth + 3 && e.children.length === 0 && cs.whiteSpace === 'nowrap' && !e.closest('.chips')) out.push('TEXT spills ' + name(e));
    if (/^(BUTTON|INPUT|SELECT)$/.test(e.tagName) || e.getAttribute('onclick')) { if ((r.height < 30 || r.width < 30) && !e.closest('.cal') && !e.closest('.dots')) out.push('SMALL tap ' + Math.round(r.width) + 'x' + Math.round(r.height) + ' ' + name(e)); }
  }
  // can the end of the content be reached and seen above the tab bar?
  root.scrollTop = 1e6;
  const last = [...root.querySelectorAll('*')].filter(vis).pop();
  if (last) { const lb = last.getBoundingClientRect().bottom, nav = document.querySelector('nav'); const lim = root.id === 'sheetBody' || root.classList.contains('full') ? innerHeight : (nav ? nav.getBoundingClientRect().top : innerHeight);
    if (lb > lim + 2) out.push('END hidden: last item bottom ' + Math.round(lb) + ' > ' + Math.round(lim) + ' ' + name(last)); }
  root.scrollTop = 0;
  return [...new Set(out)].slice(0, 25);
})()"""

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch()
        pg = await b.new_page(viewport={'width':390,'height':844}, device_scale_factor=1)
        errs=[]
        pg.on('pageerror', lambda e: errs.append(str(e)))
        pg.on('console', lambda m: m.type=='error' and errs.append(m.text))
        # fake "today" as 22 Dec 2026 with some data
        await pg.add_init_script("""
          const _D = Date; const FIX = new _D(2026,11,23,19,30).getTime();
          class FD extends _D { constructor(...a){ super(...(a.length?a:[FIX])); } static now(){ return FIX; } }
          window.Date = FD;

const _base = { load: () => localStorage.getItem('gt'), save: j => localStorage.setItem('gt', j),
  listApps: () => JSON.stringify(Array.from({length:40},(_,i)=>({pkg:'p'+i,label:'App '+i}))),
  aiLimits: () => JSON.stringify({'com.instagram.android':{min:75,goal:40,set:'2026-12-21'}}),
  screenTime: () => JSON.stringify({labels:{'com.instagram.android':'Instagram','com.whatsapp':'WhatsApp','com.google.android.youtube':'YouTube','com.unacademyapp':'Unacademy'},
    days:[{date:'2026-12-23',apps:{'com.instagram.android':95,'com.whatsapp':40,'com.google.android.youtube':35,'com.unacademyapp':20}}].concat([22,21,20,19,18,17].map(d=>({date:'2026-12-'+d,apps:{'com.instagram.android':30+d*2,'com.whatsapp':20}})))}),
  listApps: () => JSON.stringify(Array.from({length:40},(_,i)=>({pkg:'p'+i,label:'App '+i}))) };
window.Android = new Proxy(_base, { get:(t,k) => k in t ? t[k] : (() => /^(has|blocker|notif|calendarOk|dndOk)/.test(k) ? true : k==='takePomos'||k==='calendarEvents' ? '[]' : k==='timerState' ? '{"running":false}' : k==='versionCode' ? 15 : k==='lectureMinutes' ? 20 : k==='secret' ? 'ABCDEFGHJKLMNPQR' : '') });
          localStorage.setItem('gt', JSON.stringify({settings:{v:2,blocked:['com.instagram.android'],limits:{'com.google.android.youtube':45}},days:{'2026-12-21':{unlocked:'photos',lectureMin:70,maths:{score:8,total:10,ms:150000},checkinAt:'21:10',lectureManual:true},'2026-12-22':{unlocked:'skip',skipReason:'Family function all day'}},
            cal:{'2026-12-23':[{key:'BEE',title:'Deep block: BEE',tasks:'• Kirchhoff numericals\\n• Revise Ohm law',s:'08:30',e:'10:30'},{key:'BEE',title:'Udgam lecture + notes',tasks:'',s:'14:30',e:'16:30'}],'2026-12-26':[{key:'REV',title:'Review: Revision',tasks:'',s:'08:30',e:'10:30'}]},
            status:{'2026-12-23':{left:2,done:1,lines:['Kirchhoff laws (BEE)','Thevenin theorem (BEE)'],weak:{k:'BEE',score:40,name:'Kirchhoff laws'}}},deadlines:[{id:'d1',what:'Structural Analysis assignment 3 — moment distribution method for continuous beams with settlement',subject:'SA',due:'2026-12-26',time:'10:00',type:'assignment'},{id:'d2',what:'Unit test',subject:'GEO',due:'2026-12-28',type:'test',topics:'Soil classification, permeability, seepage and flow nets'},{id:'d3',what:'Lab journal',due:'2026-12-24',type:'assignment'}],parachutes:[{date:'2026-12-22',pkg:'p1',app:'App 1',reason:'movie night with cousins at home after dinner'}],topics:[{id:'a',subject:'BEE',topic:'Kirchhoff laws',date:'2026-12-21',reviews:[{due:'2026-12-22',done:false},{due:'2026-12-24',done:false}]}]}));
        """)
        await pg.goto(P)
        await pg.wait_for_timeout(600)
        async def chk(label, js):
            await pg.evaluate("closeSheet(); hideBlock(); typeof closeDrill==='function' && $('#drill').classList.contains('show') && closeDrill()")
            await pg.wait_for_timeout(150)
            try: await pg.evaluate(js)
            except Exception as e: print('!!', label, 'JS ERROR', str(e)[:150]); return
            await pg.wait_for_timeout(350)
            r = await pg.evaluate(AUDIT)
            print('==', label, 'OK' if not r else ''); [print('   ', x) for x in r]
        for w in [390, 360]:
            await pg.set_viewport_size({'width':w,'height':780})
            print('######## width', w)
            for t in ['today','learn','notes','quiz','focus','settings']:
                await chk('tab '+t, f"openTab('{t}')")
            await chk('tracker calendar', "openTab('plan')")
            await chk('tracker deadlines', "openTab('deadlines')")
            await chk('tracker week screen', "trkMode='day'; screenWeek=true; openTab('today')")
            await pg.evaluate("screenWeek=false")
            for f in ["openAssist()","chuteSheet('p1','App 1')","chuteSheet()","chutesInfo()","lectureSheet()","openCode()","openSkip()","daySheet('2026-12-23')","daySheet('2026-12-22')","reviewSheet('a')","subjectSheet('BEE')","appPicker()","limitsSheet()","lectureAppPicker()","showBlock('Instagram')","showBlock('YouTube','limit','p1')","showBlock('YouTube','bed','p1')"]:
                await chk(f, f)
            await chk('settings folds open', "openTab('settings'); document.querySelectorAll('details').forEach(d=>d.open=true)")
            await chk('maths drill', "startDrill()")
        print('JS ERRORS:', [e for e in errs if '404' not in e])
        await b.close()
asyncio.run(main())
