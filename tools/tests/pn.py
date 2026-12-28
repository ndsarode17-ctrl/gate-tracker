import asyncio, json, re
from playwright.async_api import async_playwright
s=open('/home/claude/test/sync.py').read(); exec(s[s.index("SRC="):s.index("class GH")])
NOTE={"readable":True,"title":"Darcy's law","notes":"**Darcy's law**\n- Flow is proportional to hydraulic gradient\n- q = k·i·A\n- Valid for [unclear] flow","keywords":["gradient","permeability"],"quiz":[{"q":"What is q proportional to?","a":"Hydraulic gradient"}],"check":["One word before 'flow' could not be read"]}
async def main():
  async with async_playwright() as p:
    b=await p.chromium.launch(executable_path='/usr/bin/google-chrome',args=['--no-sandbox']); q=await b.new_page(viewport={'width':390,'height':844}); errs=[]; q.on('pageerror',lambda e:errs.append(str(e)))
    await q.add_init_script(STUB+";window.ONLINE=false;window.VREQ=[];window.VRES="+json.dumps([200,json.dumps({"candidates":[{"content":{"parts":[{"text":json.dumps(NOTE)}]}}]})])+";")
    await q.goto('file:///home/claude/gate-tracker/android/app/src/main/assets/index.html'); await q.wait_for_timeout(800)
    await q.evaluate("()=>{const o=window.Android;Object.defineProperty(window,'x',{value:1})}")
    print('bridge',await q.evaluate("typeof A.gemini"))
    await q.evaluate("()=>{openTab('notes');pnSheet()}"); 
    from PIL import Image; Image.new('RGB',(1200,900),'white').save('/tmp/n.jpg')
    await q.set_input_files('#sheet input[type=file]',['/tmp/n.jpg','/tmp/n.jpg']); await q.wait_for_timeout(900)
    await q.evaluate("()=>{pn.subject='GEO';pnSave()}"); print('offline',await q.evaluate("[S.photoNotes[0].status,S.photos.length,S.topics.length]")); await q.screenshot(path='/home/claude/test/pn1.png')
    await q.evaluate("()=>{ONLINE=true}"); await q.evaluate("flushPhotoNotes()"); print('online',await q.evaluate("[S.photoNotes[0].status,S.photoNotes[0].title,S.topics.map(t=>t.topic),VREQ.length,VREQ[0]&&JSON.parse(VREQ[0]).contents[0].parts.map(p=>p.text?'text':'img')]"))
    await q.evaluate("pnOpen(S.photoNotes[0].id)"); await q.wait_for_timeout(500); await q.screenshot(path='/home/claude/test/pn2.png')
    src=open('/home/claude/gate-tracker/tools/audit_ui.py').read(); AUD=re.search(r'AUDIT = """(.*?)"""',src,re.S).group(1).replace('\\\\','\\'); print('audit',await q.evaluate(AUD))
    for name,res in (('429',[429,'{}']),('unreadable',[200,json.dumps({"candidates":[{"content":{"parts":[{"text":json.dumps(dict(NOTE,readable=False))}]}}]})]),('cut off',[200,json.dumps({"candidates":[{"content":{"parts":[{"text":"{\"title\":"}]}}]})]),('bad key',[400,'{"error":{"message":"API key not valid"}}'])):
      await q.evaluate("r=>{VRES=r;S.photoNotes[0].status='wait';S.photoNotes[0].tries=0}",res); await q.evaluate("flushPhotoNotes()"); 
      if name=='cut off': await q.evaluate("flushPhotoNotes()")
      print(name,await q.evaluate("[S.photoNotes[0].status,S.photoNotes[0].err||'']"))
    await q.evaluate("()=>{const b=document.createElement('button');b.textContent='Delete';pnDelete(S.photoNotes[0].id,b);pnDelete(S.photoNotes[0].id,b)}"); print('deleted',await q.evaluate("[S.photoNotes.length,S.photos.length,S.topics.length,Object.keys(FILES).length]"),'ERR',errs); await b.close()
asyncio.run(main())
