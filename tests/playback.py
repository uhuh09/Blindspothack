"""Run an actual 30-second session and measure the outgoing stereo signal."""
import os,sys
from pathlib import Path
from playwright.sync_api import sync_playwright
doc = Path(sys.argv[1] if len(sys.argv)>1 else "index.html").resolve().as_uri()
capture = """
window.stats = [];
window.blocks = [];
const connect = AudioNode.prototype.connect;
AudioNode.prototype.connect = function(dest,...args){
 if(dest===this.context.destination){
   const ctx=this.context, split=ctx.createChannelSplitter(2);
   connect.call(this,split);
   if(window.renderDemo){
     const proc=ctx.createScriptProcessor(4096,2,2);
     connect.call(this,proc);
     window.rate=ctx.sampleRate;
     proc.onaudioprocess=event=>{
       const l=event.inputBuffer.getChannelData(0),r=event.inputBuffer.getChannelData(1);
       const pcm=new Int16Array(l.length*2);
       for(let j=0;j<l.length;j++){
         pcm[j*2]=Math.round(l[j]*32767);
         pcm[j*2+1]=Math.round(r[j]*32767);
       }
       window.blocks.push(btoa(String.fromCharCode(...new Uint8Array(pcm.buffer))));
     };
     connect.call(proc,ctx.destination);
   }
   const probes=[0,1].map(i=>{
      const a=ctx.createAnalyser();a.fftSize=2048;
      split.connect(a,i);return a;
   });
   const data=new Float32Array(2048);
   setInterval(()=>{
     stats.push([performance.now(), ...probes.map(a=>{
        a.getFloatTimeDomainData(data);
        return data.reduce((acc,x)=>acc+x*x,0)/data.length;
     })]);
   },25);
 }
 return connect.call(this,dest,...args);
}
"""
with sync_playwright() as play:
    browser=play.chromium.launch(headless=True,executable_path=os.getenv("CHROME"))
    page=browser.new_page(viewport={"width":390,"height":844})
    errors=[]
    page.on("pageerror",lambda e: errors.append(str(e)))
    page.on('request',lambda r:errors.append(r.url) if r.url.startswith("http") else None)
    if os.getenv('CAPTURE'):
        page.add_init_script("window.renderDemo=true")
    page.add_init_script(capture)
    page.goto(doc,wait_until='networkidle')
    page.set_default_timeout(4500)
    def click(id):page.locator('#'+id).click()
    click('length')
    page.locator('[data-value="30"]').click()
    click('narrate');click('done')
    click('sun')
    page.wait_for_selector('[data-view=playing]')
    t0=page.evaluate('performance.now()')
    for i in (1,2,3):
        page.get_by_text('Step %d of 3'%i).wait_for(timeout=11500)
        print('step',i, page.locator('#title').text_content(),page.locator('#time').text_content(),flush=True)
    page.wait_for_selector('[data-view=finished]',timeout=11400)
    if os.getenv('CAPTURE'):
        import base64,wave
        with wave.open(os.environ['CAPTURE'], 'wb') as file:
            file.setnchannels(2)
            file.setsampwidth(2)
            file.setframerate(page.evaluate("window.rate"))
            for data in page.evaluate('window.blocks'):
                file.writeframes(base64.b64decode(data))
    stats=page.evaluate('window.stats')
    def energy(start,stop):
        values=[(l,r) for t,l,r in stats if start<=(t-t0)/1000<stop]
        assert values
        return tuple(round(sum(v)/len(v),9) for v in zip(*values))
    for a,b in [(0,2.6),(3.03,4.3),(5.85,7),(10,13),(14.7,17),(20,23.5),(24.9,27.1),(27.6,29.6)]:
        print('seconds',a,b,'channel powers',energy(a,b))
    l,r=energy(3.03,4.3)
    assert l>r*1.25 and r>0
    l,r=energy(5.85,7)
    assert r>l*1.25 and l>0
    assert all(min(energy(*bounds))>1e-7 for bounds in [(0,2.6),(10,13),(20,23.5),(27.6,29.6)])
    assert max(energy(24.9,27.1))<1e-8
    assert not errors,errors
    print('Passed real-time voice, direction and quiet checks')
    browser.close()
