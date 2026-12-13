"""Draw the static mountain backdrop and app icon from original canvas artwork.
Optional asset generation only. iOS uses the PNG assets in the repository.
"""
from playwright.sync_api import sync_playwright
from pathlib import Path
from base64 import b64decode
import os
root=Path(__file__).resolve().parent.parent
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.getenv('CHROME'))
 page=b.new_page(viewport={'width':430,'height':932}, device_scale_factor=3)
 page.set_content('<body style="margin:0"><canvas id="lake" style="display:block;width:100vw;height:100vh"></canvas>')
 script=(root/'Tools/lake.js').read_text().replace('2, 2400/w, 2160/h','3, 3400/w, 3400/h')
 page.add_script_tag(content=script)
 for name,w,h in [('Lake',430,932),('Icon',512,512)]:
  page.set_viewport_size({'width':w,'height':h})
  page.wait_for_function('document.querySelector("canvas").width === '+str(w*3))
  if name=='Icon':
   page.evaluate("""()=>{
     const old=document.querySelector("canvas"),c=document.createElement('canvas');
     c.id='icon';c.width=c.height=1024;document.body.appendChild(c);
     const d=c.getContext('2d',{alpha:false});
     d.drawImage(old,0,0,1024,1024);
     let glow=d.createRadialGradient(512,429,130,512,429,398);
     glow.addColorStop(0,"#ffca83aa");glow.addColorStop(1,"#ffbc8000");
     d.fillStyle=glow;d.fillRect(0,0,1024,1024);
     for(const r of [234,192]){
       d.beginPath();d.arc(512,429,r,0,Math.PI*2);d.lineWidth=4;d.strokeStyle="#fff8dd99";d.stroke();
     }
     d.beginPath();d.arc(512,429,152,0,Math.PI*2);
     const g=d.createLinearGradient(0,320,0,581);g.addColorStop(0,"#fffbe0");g.addColorStop(1,"#ffd397");d.fillStyle=g;d.fill();
     d.strokeStyle="#ffdfab";d.lineCap="round";d.lineWidth=14;
     for(const [y,w] of [[655,116],[704,75],[752,38]]){
       d.beginPath();d.moveTo(512-w,y);d.quadraticCurveTo(512-w*.48,y-19,512,y);d.quadraticCurveTo(512+w*.48,y+19,512+w,y);d.stroke();
     }
   }""")
  sel='#lake' if name=='Lake' else '#icon'
  dest='Assets.xcassets/Lake.imageset/Lake.png' if name=='Lake' else 'Assets.xcassets/AppIcon.appiconset/Icon.png'
  (root/'Cove'/dest).write_bytes(b64decode(page.locator(sel).evaluate('e=>e.toDataURL().split(",")[1]')))
 b.close()
