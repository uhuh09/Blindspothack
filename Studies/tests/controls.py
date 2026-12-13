"""Browser interaction checks. Set SHOTS to an existing folder to save previews."""
from pathlib import Path
import os,sys
from playwright.sync_api import sync_playwright
doc=Path(sys.argv[1] if len(sys.argv)>1 else 'index.html').resolve().as_uri()
with sync_playwright() as p:
 b=p.chromium.launch(headless=True,executable_path=os.getenv('CHROME'))
 errors=[]
 for w,h in ((1360,850),(390,844),(320,640)):
    page=b.new_page(viewport={'width':w,'height':h},reduced_motion='reduce' if w==320 else 'no-preference')
    page.set_default_timeout(3800)
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.goto(doc,wait_until='networkidle')
    def shot(name):
        if os.getenv('SHOTS'):
            page.screenshot(path=str(Path(os.environ['SHOTS'])/(name+str(w)+'.png')),full_page=True)
    def click(id): page.locator('#'+id).click()
    def view(v):page.wait_for_selector('[data-view="'+v+'"]')
    def text(id):return page.locator('#'+id).inner_text()
    def check_layout():
        for a,b in [('header','#intro'),('#intro','#player'),('#player','.below'),('.below','#config'),('.below','#active'),('#player','#finished')]:
            first,second=map(lambda q:page.locator(q).bounding_box(),(a,b))
            if first and second:assert first['y']+first['height']<second['y'],(a,b,w,first,second)
    shot('home');check_layout()
    click('about');shot('about');page.keyboard.press('Escape');view('home')
    click('prefs');shot('settings')
    click('preview');page.wait_for_timeout(210)
    assert text('previewStatus')=='Left',text('previewStatus')
    click('preview');assert text('previewStatus')=='Test stopped.'
    page.locator('#volume').fill('22');page.locator('[data-value=color]').click();click('reduce');click('done')
    click('length');page.locator('[data-value="30"]').click()
    click('narrate');click('done')
    click('sun');view('playing');shot('running');check_layout()
    click('sun');view('paused');shot('paused')
    old=text('time');page.wait_for_timeout(340);assert text("time")==old
    click('sun');view('playing')
    click('nextStep');view('playing');assert text('title')=='Find a color.'
    click('repeat');view('playing');assert text('time')=='0:20'
    page.evaluate("navigator.mediaDevices.dispatchEvent(new Event('devicechange'))")
    view('paused');shot('interrupted');check_layout()
    click('quiet');view('playing');assert page.locator('#quiet').is_hidden()
    click('nextStep');view('playing');click('nextStep');view('finished');shot('finished')
    page.get_by_text('Uncomfortable').click()
    assert 'stop here' in text('title')
    click('home');view('home')
    click('mode');page.locator('[data-value=silent]').click()
    assert page.locator('#narrate').is_disabled()
    click('startLabel');view('playing')
    assert 'Look around.'==text('title')
    click('prefs');click('done');view('paused')
    page.keyboard.press('Escape');view('home')
    click('mode');page.locator('[data-value=center]').click()
    click('sun');view('playing')
    click('end');view('home')
    page.reload(wait_until='networkidle')
    assert page.locator('#narrate').get_attribute('aria-checked')=='false'
    assert 'Centered' in text('mode')
    click('prefs');assert text('level')=='22%';click('done')
    print('passed',w,h,flush=True)
    page.close()
 assert not errors,errors
 b.close()
