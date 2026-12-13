(() => {
'use strict';
const $ = id=>document.getElementById(id);
const icon = id=>'<svg aria-hidden="true"><use href="#'+id+'"/></svg>';
const defaults={duration:90,mode:'spatial',anchor:'hands',volume:42,reduced:false,voice:false};
const lengths={30:'30 sec',90:'90 sec',180:'3 min'};
const modes={spatial:'Spatial',center:'Centered',silent:'Silent'};
const anchors={
  hands:['Hands','Notice the texture of something your hands are touching.'],
  feet:['Feet','Notice the surface supporting your feet.'],
  color:['Color','Find a color nearby. Notice where it gets lighter or darker.']
};
let choices={...defaults},local=true;
try{
  const pref=JSON.parse(localStorage.getItem('cove1')||'{}');
  if([30,90,180].includes(pref.duration))choices.duration=pref.duration;
  if(Object.keys(modes).includes(pref.mode))choices.mode=pref.mode;
  if(Object.keys(anchors).includes(pref.anchor))choices.anchor=pref.anchor;
  if(pref.volume>=1&&pref.volume<=100)choices.volume=Number(pref.volume);
  choices.reduced=pref.reduced===true;
}catch{local=false}
function save(){
  const {voice,...stored}=choices; // Spoken audio always requires opt-in on a fresh page.
  try{localStorage.setItem('cove1',JSON.stringify(stored));}catch{local=false;}
  settingsLabels();
}
function settingsLabels(){
  const silent=choices.mode==='silent';
  $('mode').querySelector('span').textContent=modes[choices.mode];
  $('length').querySelector('span').textContent=lengths[choices.duration];
  $('length').setAttribute('aria-label','Duration, '+choices.duration+' seconds');
  $('mode').setAttribute('aria-label','Sound, '+modes[choices.mode]);
  $('narrate').setAttribute('aria-checked',String(choices.voice));
  $('narrate').disabled=silent;
  $('hint').textContent=silent?'Silent mode uses on-screen prompts only.':choices.voice?
    'Voice uses your current audio output. Check your headphones.':choices.mode==='center'?
    'Sound stays in the center. Start at low volume.':'Headphones recommended. Start at low volume.';
  $('config').querySelector('.hint svg').style.display=silent?'none':'';
  if(view==='home') $('subtitle').textContent=silent?'Three quiet prompts to notice the world around you.':'Follow gentle sounds back to your surroundings.';
}
let view='home', run, index=0, offset=0, began=0, timer=0, request=0, previewTimers=[],lastChime=false;
const operating=()=>view==='playing'||view==='paused'||view==='loading';
const stepLength=()=>run.duration/3;
const key=()=>['chime',run.anchor,'room'][index];
const elapsed=()=>offset+(view==='playing'?(performance.now()-began)/1000:0);
function description(){
  const silent=run.mode==='silent';
  switch(index){
    case 0: return silent?['Look around.','Find an object nearby. Trace its outline with your eyes.']:
      ['Follow the chime.',run.mode==='spatial'?'Notice where each chime seems to come from.':'Notice the sound as it rises and fades.'];
    case 1: return [run.anchor==='color'?'Find a color.':run.anchor==='feet'?'Notice your feet.':'Notice your hands.',anchors[run.anchor][1]];
    case 2: return ['Listen to the room.',silent?'Notice a sound around you, or a moment of quiet.':'As the chimes fade, listen for one sound in the room.'];
  }
}
function render(next,message=''){
  view=next;
  $('app').dataset.view=view;
  const home=view==='home',paused=view==='paused',finished=view==='finished',loading=view==='loading';
  const [heading,desc]=home?['Take a moment.','']:finished?['Session complete.','How did this exercise feel for you?']:loading?
    ['Getting ready…','You can switch to silence at any time.']:paused?['Paused.',message||'Continue when you want, or end the session here.']:description();
  $('title').textContent=heading;$('subtitle').textContent=desc;
  $('config').hidden=!home;$('active').hidden=!operating();$('finished').hidden=!finished;
  $('startLabel').hidden=!home;$('track').hidden=!operating()||loading;
  $('notice').textContent=home?message:'';
  $('sun').querySelector('.playericon use').setAttribute('href',finished?'#tick':home||paused?'#play':'#pause');
  $('sun').setAttribute('aria-label',finished?'Complete':home?'Start session':paused?'Resume session':loading?'Preparing session':'Pause session');
  $('sun').disabled=finished||loading;
  $('repeat').hidden=$('nextStep').hidden=!operating()||loading;
  $('nextStep').querySelector('span').textContent=index===2?'Finish':'Next';
  $('quiet').hidden=!operating()||run?.mode==='silent';
  $('runHelp').textContent=paused?'Repeat restarts this step. Next moves on.':'You can skip any cue or stop at any time.';
  if(home||finished)$('sun').querySelector('circle').style.strokeDashoffset='100';
  if(operating()&&!loading) {
    $('stage').textContent='Step '+(index+1)+' of 3';
    clock();
  }
  if(finished){
    $('responses').hidden=false;
    $('home').focus({preventScroll:true});
  }
  settingsLabels();
}
function clock(){
  const current=index*stepLength()+elapsed();
  const remaining=Math.max(0,Math.ceil(run.duration-current));
  const text=Math.floor(remaining/60)+':'+String(remaining%60).padStart(2,'0');
  if($('time').textContent!==text)$('time').textContent=text;
  $('sun').querySelector('circle').style.strokeDashoffset=String(100-100*Math.min(1,current/run.duration));
}
function stop(){
  request++;
  clearInterval(timer);clearTimeout(startTimeout);
  sound.silence();
  document.querySelectorAll('.ring').forEach(node=>node.remove());
}
function showHome(){
  stop();render('home');$('sun').focus({preventScroll:true});
}
function complete(){
  stop();render('finished');
}
function pause(message){
  if(view!=='playing' && view!=='loading')return;
  offset=Math.min(elapsed(),stepLength()-.05);
  stop();render('paused',message);
}
function failAudio(){
  stop();
  if(!operating())return;
  render('paused','Sound is unavailable. Try again or choose silence.');
}
let startTimeout;
async function playStep(step,resume=false){
  stop();
  const seq=request;
  if(!resume)offset=0;
  index=step;
  lastChime=false;
  render('loading');
  startTimeout=setTimeout(()=>{if(seq===request)failAudio()},4200);
  try{
    await sound.prepare(run, pause);
    if(request!==seq)return;
    clearTimeout(startTimeout);
    if(document.hidden){pause('The page was hidden. Continue when you want.');return;}
    // Resume at the saved time. Replay narration only on an explicit repeat.
    sound.step(key(),{...run,voice:run.voice && (!resume||offset<.4)});
    began=performance.now();
    render('playing');
    timer=setInterval(tick,50);
    tick();
  }catch(err){if(seq===request)failAudio()}
}
function tick(){
  if(view!=='playing')return;
  const t=elapsed();
  if(t>=stepLength()){
    if(index<2)playStep(index+1);
    else complete();
    return;
  }
  clock();
  if(index===2&&!lastChime&&stepLength()-t<=2.65){
    lastChime=true;sound.conclude(run);
    return;
  }
  const side=sound.tick(key(),t,stepLength(),run);
  if(side!==undefined&&!run.reduced&&!matchMedia('(prefers-reduced-motion: reduce)').matches){
    const ring=document.createElement('div');
    ring.className='ring';ring.style.marginLeft=(side<0?-15:0)+'%';ring.style.marginRight=(side>0?-15:0)+'%';
    ring.onanimationend=()=>ring.remove();$('player').append(ring);
  }
}
function mainAction(){
  if(view==='home'){
    run={...choices};playStep(0);
  }else if(view==='playing')pause();
  else if(view==='paused')playStep(index,true);
}
$('sun').onclick=$('startLabel').onclick=mainAction;
$('repeat').onclick=()=>playStep(index);
$('nextStep').onclick=()=>index===2?complete():playStep(index+1);
$('end').onclick=$('home').onclick=showHome;
$('quiet').onclick=()=>{run.mode='silent';run.voice=false;playStep(index);};
$('responses').onclick=e=>{
  if(e.target.tagName!=='BUTTON')return;
  const reply=[
    ['Take your time.','You can come back to these cues whenever you like.'],
    ['That’s okay.','There’s no result you need to reach. You can leave it here.'],
    ['We’ll stop here.','Sound is off. If you feel unsettled, consider reaching out to someone you trust.']
  ][[...$('responses').children].indexOf(e.target)];
  $('responses').hidden=true;
  $('title').textContent=reply[0];$('subtitle').textContent=reply[1];
  $('home').focus({preventScroll:true});
};

// Settings stay on this device. Session outcomes aren't stored.
function clearPreview(){
  request++;previewTimers.forEach(clearTimeout);previewTimers=[];sound.silence();
  if($('preview'))$('preview').textContent='Test sound';
}
function dismiss(){clearPreview();$('sheet').close();}
$('dismiss').onclick=$('done').onclick=dismiss;
$('sheet').addEventListener('cancel',()=>clearPreview());
$('sheet').onclick=e=>{if(e.target===$('sheet')){
  const b=$('sheet').getBoundingClientRect();
  if(e.clientX<b.left||e.clientX>b.right||e.clientY<b.top||e.clientY>b.bottom)dismiss();
}};
function sheet(title,html,button='Done'){
  if(operating())pause();
  clearPreview();
  $('sheetTitle').textContent=title;$('contents').innerHTML=html;$('done').textContent=button;
  $('done').onclick=dismiss;
  $('sheet').showModal();$('sheet').scrollTop=0;
}
function row(group,value,label,note){
  return '<button class="row" data-group="'+group+'" data-value="'+value+'" aria-pressed="'+(choices[group]===value)+'"><span>'+label+
    (note?'<small>'+note+'</small>':'')+'</span>'+icon('tick')+'</button>';
}
$('contents').addEventListener('click',e=>{
  const btn=e.target.closest('.row');
  if(!btn)return;
  const {group,value}=btn.dataset;
  choices[group]=group==='duration'?Number(value):value;
  if(choices.mode==='silent')choices.voice=false;
  save();
  if(group==='anchor'){
    document.querySelectorAll('.row').forEach(b=>b.setAttribute('aria-pressed',String(b===btn)));
  }else dismiss();
});
$('length').onclick=()=>sheet('Session length','<p>Each session has three equal steps. You can repeat or skip any of them.</p>'+
    row('duration',30,'30 seconds','A quick introduction')+row('duration',90,'90 seconds','Space between cues')+row('duration',180,'3 minutes','More time to listen'));
$('mode').onclick=()=>sheet('Sound mode','<p>Choose what feels comfortable right now.</p>'+
    row('mode','spatial','Spatial','Chimes alternate between left, right and center. Best with headphones.')+
    row('mode','center','Centered','Both sides play the same sound.')+
    row('mode','silent','Silent','Read one short prompt at a time. No audio plays.'));
$('narrate').onclick=()=>{
  if(choices.voice){choices.voice=false;save();return;}
  sheet('Voice guide','<p>A soft, synthesized voice reads a cue at each step. You can look away and leave this page open.</p>'+
    '<p>Speech uses your current audio output, which could be a speaker. Check your headphones and turn the volume down first.</p>'+
    '<p class="fine">The guide switches off when you reload this page.</p>','Turn on voice');
  $('done').onclick=()=>{choices.voice=true;save();dismiss()};
};
$('prefs').onclick=()=>{
  const p=operating()?run:choices;
  const muted=p.mode==='silent';
  sheet('Settings',
    '<label for="volume">Sound level</label><div class="vol">'+icon('loudspeaker')+'<input id="volume" type="range" min="1" max="100" value="'+choices.volume+'"><output id="level" for="volume">'+choices.volume+'%</output></div>'+
    '<button id="preview" '+(muted?'disabled':'')+'>Test sound</button><p role="status" id="previewStatus">'+(muted?'Silent mode is on.':'Start low. Audio may come through a speaker.')+'</p>'+
    '<h3>Your second cue</h3><p class="fine">Choose what to notice in step two.'+(operating()?' Changes apply next session.':'')+'</p>'+
    Object.entries(anchors).map(([k,[label,note]])=>row('anchor',k,label,note)).join('')+
    '<button id="reduce" role="switch" aria-checked="'+choices.reduced+'">Turn off chime ripples<i></i></button>'+
    '<p class="fine">'+(local?'Preferences stay in this browser.':'Preferences last until this page closes.')+' No session history is saved.</p>');
  $('volume').oninput=e=>{
    choices.volume=Number(e.target.value);p.volume=choices.volume;
    $('level').textContent=p.volume+'%';sound.volume(p.volume);save();
  };
  $('reduce').onclick=()=>{
    choices.reduced=!choices.reduced;p.reduced=choices.reduced;
    $('reduce').setAttribute('aria-checked',String(choices.reduced));save();
  };
  $('preview').onclick=()=>preview(p);
};
async function preview(p){
  if($('preview').textContent==='Stop test'){
    clearPreview();$('previewStatus').textContent='Test stopped.';return;
  }
  clearPreview();
  const seq=request;
  $('preview').textContent='Stop test';
  const status=text=>{$('previewStatus').textContent=text};
  function interrupted(){clearPreview();status('Test stopped. Check your audio output.');}
  const later=(fn,ms)=>previewTimers.push(setTimeout(()=>{if(request===seq)fn()},ms));
  try{
    status('Preparing…');later(interrupted,11000);
    await sound.prepare(p,interrupted);
    if(request!==seq)return;
    sound.begin();
    if(p.voice){status('Voice guide');sound.speak('test')}
    const base=p.voice?1950:0;
    [-1,1,0].forEach((v,i)=>later(()=>{
      status(p.mode==='spatial'?['Left','Right','Center'][i]:'Centered');
      sound.chime([329.63,392,293.66][i],v,p.mode);
    },base+i*1380));
    later(()=>{clearPreview();status('Sound test complete.')},base+5230);
  }catch{if(seq===request)interrupted()}
}
$('about').onclick=()=>sheet('How Cove works',
  '<p>Cove is a brief grounding exercise for moments when things feel distant or unreal. You decide when to begin and when to stop.</p>'+
  '<h3>Listen, notice, then look away</h3><p>Press the sun. Follow the chimes, notice a texture or a color, then listen to the room as the chimes fade. Choose a different second cue in Settings.</p>'+
  '<p>For eyes-free use, turn on Voice guide first. Keep the page open and the device awake. Headphones help with direction. Audio may play on your speakers.</p>'+
  '<h3>Stay in control</h3><p>Use Cove somewhere you can pause safely. Skip any cue, choose silence or stop if you feel worse. Don’t use it while driving.</p>'+
  '<p>Press Space to pause or resume when the page has focus. Escape ends a session or closes a menu. Switching away pauses playback.</p>'+
  '<h3>Private by design</h3><p>Your device plays the sounds locally. Cove doesn’t read your typing, listen to your microphone, track your body or keep your responses.</p>'+
  '<p class="fine">This prototype can’t detect or treat dissociation. For recurring or distressing symptoms, talk to a healthcare professional. If you’re in immediate danger, contact local emergency services.</p>'+
  '<p class="fine"><a href="https://www.mind.org.uk/information-support/types-of-mental-health-problems/dissociation-and-dissociative-disorders/how-to-cope-with-dissociation/" target="_blank" rel="noreferrer">Read Mind’s guidance on dissociation ↗</a></p>');
document.addEventListener('keydown',e=>{
  if($('sheet').open||e.repeat||e.ctrlKey||e.metaKey||e.altKey)return;
  if(e.key==='Escape' && (operating()||view==='finished'))showHome();
  if(e.code==='Space' && !e.target.closest('button,input,a')){e.preventDefault();mainAction();}
});
function hidden(){
  if(operating())pause('Cove paused when you left. Check your sound before continuing.');
  clearPreview();
  if($('previewStatus'))$('previewStatus').textContent='Playback stopped.';
}
document.addEventListener('visibilitychange',()=>{if(document.hidden)hidden()});
window.addEventListener('pagehide',hidden);
render('home');

})();
