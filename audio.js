// All sounds share a kill switch. No microphone, speech service, or network.
const sound = (() => {
  let context, master, bus, voiced, bank, interrupted, latest;
  const tones = new Map();
  function changeDevice(){
    if (!bus) return;
    silence();
    interrupted?.('Your audio device may have changed. Check the output before continuing.');
  }
  navigator.mediaDevices?.addEventListener?.('devicechange',changeDevice);
  function init(){
    if (context) return;
    const Audio = window.AudioContext || window.webkitAudioContext;
    context = new Audio();
    master = context.createGain(); master.gain.value=0;
    // Keep narration and centered chimes duplicated equally on both channels,
    // including when the last spatial source disconnects.
    master.channelCount = 2;
    master.channelCountMode = 'explicit';
    master.channelInterpretation = 'speakers';
    master.connect(context.destination);
    context.addEventListener?.('sinkchange',changeDevice);
    context.onstatechange=()=>{
      if (bus && context.state!=='running') {
        silence(); interrupted?.('Audio was interrupted. Check your sound before continuing.');
      }
    };
  }
  function volume(n){
    if(master) master.gain.setTargetAtTime(n/100,context.currentTime,.022);
  }
  function silence(){
    if (!bus) return;
    bus.disconnect();bus=null;latest=null;
  }
  async function prepare(opts, onInterrupt){
    silence();
    if(opts.mode==='silent')return;
    init();
    interrupted=onInterrupt;
    const started = context.resume();
    volume(opts.volume);
    if (opts.voice && !bank){
      bank=Promise.all(Object.entries(clips).map(async ([key,b64])=>{
        const buffer=Uint8Array.from(atob(b64),c=>c.charCodeAt(0)).buffer;
        return [key, await context.decodeAudioData(buffer)];
      })).then(Object.fromEntries).catch(e=>{bank=null;throw e});
    }
    await started;
    if (opts.voice) voiced=await bank;
    if (context.state!=='running')throw Error('Audio unavailable');
  }
  function begin(){
    silence();bus=context.createGain();bus.connect(master);
  }
  function speak(key, at=0){
    const src=context.createBufferSource();
    src.buffer=voiced[key];src.connect(bus);src.start(context.currentTime+at);
  }
  // A soft mallet with two slightly detuned fundamentals and short overtones.
  function note(hz){
    if(tones.has(hz))return tones.get(hz);
    const rate=context.sampleRate;
    const buf=context.createBuffer(1,Math.floor(4.6*rate),rate), samples=buf.getChannelData(0);
    const sine=x=>Math.sin(x*2*Math.PI);
    for(let i=0;i<samples.length;i++){
      const t=i/rate, p=t*hz;
      const wave=(sine(p)+.38*sine(p+.32*t))*Math.exp(-1.02*t)+
        .24*sine(p*2.003)*Math.exp(-1.98*t)+.14*sine(p*3.012)*Math.exp(-2.95*t)+
        .08*sine(p*4.14)*Math.exp(-5.1*t);
      samples[i]=wave*.128*(1-Math.exp(-24*t))*Math.min(1,(4.6-t)*4);
    }
    tones.set(hz,buf);return buf;
  }
  function chime(hz,side,mode,level=1){
    if(!bus)return;
    const src=context.createBufferSource(), gain=context.createGain();
    src.buffer=note(hz);
    gain.gain.value=level;
    src.connect(gain);
    if(mode==='spatial' && side){
      if(context.createPanner){
        const pan=context.createPanner();pan.panningModel='HRTF';
        const angle=side*.98;
        const x=Math.sin(angle),z=-Math.cos(angle);
        if(pan.positionX){pan.positionX.value=x;pan.positionZ.value=z;}
        else pan.setPosition(x,0,z);
        gain.connect(pan);pan.connect(bus);
      }else{
        const pan=context.createStereoPanner();pan.pan.value=side*.74;
        gain.connect(pan);pan.connect(bus);
      }
    }else gain.connect(bus);
    src.start();
  }
  // Once skipped, paused or stopped, no queued note from the old step can play.
  function step(key,opts){
    if(opts.mode==='silent')return;
    begin();
    if(opts.voice)speak(key,.14);
    if(key==='room')chime(293.66,0,opts.mode,.45);
    latest=-1;
  }
  function tick(key,elapsed,duration,opts){
    if (!bus || key==='room')return;
    const first=key==='chime';
    const start=opts.voice?(first?3:4.5):.18, spacing=first?2.72:4.6;
    const n=Math.floor((elapsed-start)/spacing);
    if(n<0 || n===latest || elapsed>duration-.78)return;
    latest=n;
    const pattern=[-1,1,0,1,-1,0], pitch=[329.63,392,293.66,369.99,329.63,246.94];
    const side=first?pattern[n%6]:0;
    chime(first?pitch[n%6]:[293.66,246.94,220][n%3],side,opts.mode,first?1:.61);
    return opts.mode==='spatial'?side:0;
  }
  function conclude(opts){
    if(opts.mode==='silent')return;
    begin();
    if(opts.voice)speak('finish');else chime(261.63,0,opts.mode,.56);
  }
  return { prepare,step,tick,conclude,volume,silence,begin,speak,chime };
})();
